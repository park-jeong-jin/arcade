package com.arcade.room;

import com.arcade.chat.ChatMessage;
import com.arcade.chat.ChatMessage.MessageType;
import com.arcade.chat.Nicknames;

import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.messaging.handler.annotation.MessageMapping;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.messaging.simp.SimpMessageHeaderAccessor;
import org.springframework.messaging.simp.SimpMessageSendingOperations;
import org.springframework.messaging.simp.SimpMessageType;
import org.springframework.scheduling.TaskScheduler;
import org.springframework.stereotype.Controller;

/**
 * 방 만들기/입장/퇴장과 게임 진행. 한 사람은 한 번에 방 하나에만 들어간다.
 * 방이 바뀔 때마다 목록은 /topic/rooms 로 전체에게, 방 상태는 /user/queue/room 으로 방 안의 사람에게 보낸다.
 */
@Controller
public class RoomController {

    private static final Logger log = LoggerFactory.getLogger(RoomController.class);

    /** 동시에 열 수 있는 방. 누가 연결을 잔뜩 열어 방을 만들어도 메모리가 차지 않게 */
    static final int MAX_ROOMS = 200;

    /** 같은 사람을 다시 초대할 수 있을 때까지. 클라이언트 UserList.tsx의 INVITE_MS와 같다 */
    private static final long INVITE_MS = 10_000;

    /** 연결이 끊긴 사람의 자리를 비워두는 시간 */
    private static final Duration GRACE = Duration.ofSeconds(30);
    /** 탭을 닫은 사람을 내보내기까지. 새로고침도 똑같이 보여서, 다시 연결될 만큼은 기다린다 */
    private static final Duration CLOSED_GRACE = Duration.ofSeconds(3);

    public record CreateRequest(String title, GameType game) {}
    public record JoinRequest(long id, boolean spectate) {}
    /** session은 방 상태로 받은 비밀 값(Room.View.session). newTab은 있던 탭이 아니라 새로 연 탭에서 돌아가려는 것 */
    public record ResumeRequest(String session, boolean newTab) {}
    public record SeatRequest(int seat) {}
    public record MoveRequest(int cell) {}
    public record GameRequest(GameType game) {}
    public record TitleRequest(String title) {}
    public record TypeRequest(String text) {}
    public record ShootRequest(int stone, double dx, double dy) {}
    public record ReadyRequest(boolean ready) {}
    public record ReserveRequest(boolean on) {}
    public record InviteRequest(String name) {}
    /** 초대받은 사람에게 보내는 것. from은 초대한 사람 */
    public record Invite(long id, String title, GameType game, String from) {}
    public record JarRequest(List<Integer> items, int score, boolean over) {}
    /** 알까기 포인터. x, y는 판 좌표, stone은 당기는 중인 돌(-1 없음)과 당긴 만큼(dx, dy). on이 false면 판 밖으로 나갔다 */
    public record PointerRequest(double x, double y, int stone, double dx, double dy, boolean on) {}
    public record Pointer(String name, double x, double y, int stone, double dx, double dy, boolean on) {}

    // ponytail: 모든 방이 락 하나(synchronized)를 같이 쓴다. 방이 아주 많아져 느려지면 방별 락으로
    private final Map<Long, Room> rooms = new LinkedHashMap<>();
    private final Map<String, Room> roomBySession = new HashMap<>();
    private final Map<String, Long> invitedAt = new HashMap<>(); // "보낸 세션>받는 세션" -> 시각. 연달아 초대하지 못하게
    private long lastId;

    private final SimpMessageSendingOperations messagingTemplate;
    private final TaskScheduler scheduler;
    private final Nicknames nicknames;

    public RoomController(SimpMessageSendingOperations messagingTemplate,
                          @Qualifier("messageBrokerTaskScheduler") TaskScheduler scheduler, Nicknames nicknames) {
        this.messagingTemplate = messagingTemplate;
        this.scheduler = scheduler;
        this.nicknames = nicknames;
    }

    /** 방을 만들면 방장이 되고 흑으로 앉는다 */
    @MessageMapping("/room.create")
    public synchronized void create(@Payload CreateRequest request, SimpMessageHeaderAccessor accessor) {
        String name = Nicknames.current(accessor);
        String session = accessor.getSessionId();
        String title = Room.cleanTitle(request.title());
        if (request.game() == null) {
            throw new IllegalArgumentException("게임을 선택하세요.");
        }
        if (roomBySession.containsKey(session)) {
            throw new IllegalArgumentException("이미 방에 들어가 있습니다.");
        }
        if (rooms.size() >= MAX_ROOMS) {
            throw new IllegalArgumentException("방이 너무 많습니다. 잠시 뒤에 다시 만들어주세요.");
        }
        Room room = new Room(++lastId, title, request.game());
        rooms.put(room.id, room);
        roomBySession.put(session, room);
        update(room, () -> room.enter(session, name, false), name + "님이 방을 만들었습니다.");
    }

    @MessageMapping("/room.join")
    public synchronized void join(@Payload JoinRequest request, SimpMessageHeaderAccessor accessor) {
        String name = Nicknames.current(accessor);
        String session = accessor.getSessionId();
        Room room = rooms.get(request.id());
        if (room == null) {
            throw new IllegalArgumentException("없어진 방입니다.");
        }
        if (roomBySession.containsKey(session)) {
            throw new IllegalArgumentException("이미 방에 들어가 있습니다.");
        }
        update(room, () -> {
            room.enter(session, name, request.spectate());
            roomBySession.put(session, room);
        }, name + (request.spectate() ? "님이 관전하러 들어왔습니다." : "님이 참가했습니다."));
    }

    /** 다시 연결한 뒤 예전에 받은 비밀 값으로 있던 방에 돌아간다. 이미 정리됐으면 방에 없다고 알려준다 */
    @MessageMapping("/room.resume")
    public synchronized void resume(@Payload ResumeRequest request, SimpMessageHeaderAccessor accessor) {
        String name = Nicknames.current(accessor);
        String session = accessor.getSessionId();
        String oldSession = rooms.values().stream().map(r -> r.sessionOf(request.session())).filter(Objects::nonNull).findFirst().orElse(null);
        if (roomBySession.containsKey(session)) {
            throw new IllegalArgumentException("이미 방에 들어가 있습니다.");
        }
        Room held = roomBySession.get(oldSession);
        if (request.newTab() && held != null && !held.isOffline(oldSession)) {
            return; // 다른 탭에서 하는 중이다. 새 탭이 자리를 뺏지 않는다
        }
        Room room = roomBySession.remove(oldSession);
        if (room == null) {
            sendToSession(session, "/queue/room", "null");
            return;
        }
        roomBySession.put(session, room);
        boolean wasOffline = room.isOffline(oldSession);
        String heldName = room.nameOf(oldSession);
        sendToSession(session, "/queue/room-history", room.chat.list());
        update(room, () -> room.resume(oldSession, session, name),
                wasOffline ? name + "님이 다시 연결되었습니다." : null);
        if (wasOffline) {
            // 끊긴 동안 잡아둔 닉네임을 푼다. 입장할 때 이어받았으면 그대로고, 아니면 클라이언트가 목록에서 풀린 걸 보고 그 이름으로 바꾼다
            releaseName(heldName, oldSession);
            broadcastRooms(); // 혼자 있던 방이면 끊긴 동안 목록에서 숨겨졌다. 요약은 그대로라 update가 보내지 않는다
        } else {
            sendToSession(oldSession, "/queue/room", "null"); // 서버가 아직 모르는 끊긴 연결이거나, 복제된 탭
        }
    }

    /** 방 안에서 자리 이동. seat는 0 흑, 1 백, -1 관전 */
    @MessageMapping("/room.seat")
    public synchronized void seat(@Payload SeatRequest request, SimpMessageHeaderAccessor accessor) {
        Room room = currentRoom(accessor);
        int seat = request.seat();
        List<String> seats = room.game().seats;
        String to = seat >= 0 && seat < seats.size() ? seats.get(seat) + " 자리로" : "관전으로";
        update(room, () -> room.moveTo(accessor.getSessionId(), seat),
                Nicknames.current(accessor) + "님이 " + to + " 옮겼습니다.");
    }

    @MessageMapping("/room.leave")
    public synchronized void leave(SimpMessageHeaderAccessor accessor) {
        String session = accessor.getSessionId();
        leave(session);
        sendToSession(session, "/queue/room", "null"); // 클라이언트에서 JSON null로 읽는다 = 방에 없음
    }

    @MessageMapping("/room.resign")
    public synchronized void resign(SimpMessageHeaderAccessor accessor) {
        Room room = currentRoom(accessor);
        update(room, () -> room.resign(accessor.getSessionId()), Nicknames.current(accessor) + "님이 기권했습니다.");
    }

    @MessageMapping("/room.move")
    public synchronized void move(@Payload MoveRequest request, SimpMessageHeaderAccessor accessor) {
        Room room = currentRoom(accessor);
        String name = Nicknames.current(accessor);
        if (room.game() == GameType.TERRITORY && room.playing()) {
            room.place(accessor.getSessionId(), request.cell()); // 방향만 바뀐다. 다음 틱에 보낸다
            if (request.cell() >= Territory.LATE) sendViews(room); // 한 걸음을 물렀으면 말이 엉뚱한 쪽으로 더 가 보이지 않게 바로
            return;
        }
        update(room, () -> room.place(accessor.getSessionId(), request.cell()), null);
        // 리버시에서 상대가 둘 곳이 없을 때. 도트 앤 박스는 상자를 채울 때마다 이어 두니 알리지 않는다
        if (room.game() == GameType.OTHELLO && room.playing() && name.equals(room.turnName())) {
            sendNotice(room, "상대가 둘 곳이 없어 " + name + "님이 한 번 더 둡니다.");
        }
        SumTen.Event event = room.sumEvent();
        if (event != null) {
            sendNotice(room, event == SumTen.Event.SHUFFLED ? "지울 곳이 없어 숫자를 섞었어요." : "지울 곳이 없어 새 판을 줬어요.");
        }
    }

    @MessageMapping("/room.start")
    public synchronized void start(SimpMessageHeaderAccessor accessor) {
        Room room = currentRoom(accessor);
        update(room, () -> room.start(accessor.getSessionId()), "게임을 시작합니다.");
    }

    /** 방장이 게임 중이 아닐 때 게임을 바꾼다 */
    @MessageMapping("/room.game")
    public synchronized void game(@Payload GameRequest request, SimpMessageHeaderAccessor accessor) {
        Room room = currentRoom(accessor);
        update(room, () -> room.changeGame(accessor.getSessionId(), request.game()),
                request.game() == null ? null : "게임을 " + request.game().label + "(으)로 바꿨습니다.");
    }

    /** 방장이 방 제목을 바꾼다. 게임 중에도 된다 */
    @MessageMapping("/room.title")
    public synchronized void title(@Payload TitleRequest request, SimpMessageHeaderAccessor accessor) {
        Room room = currentRoom(accessor);
        update(room, () -> room.retitle(accessor.getSessionId(), request.title()), "방 제목을 바꿨습니다.");
    }

    @MessageMapping("/room.rules")
    public synchronized void rules(@Payload Rules rules, SimpMessageHeaderAccessor accessor) {
        Room room = currentRoom(accessor);
        update(room, () -> room.changeRules(accessor.getSessionId(), rules), null);
    }

    /**
     * 게임방 채팅. 같은 방의 플레이어와 관전자에게만 보낸다.
     * 그림 맞히기나 퀴즈 중에는 정답이면 채팅 대신 맞혔다고 알리고, 그리는 사람이나 관전자가 제시어를 쓰면 막는다. 라이어 게임은 제시어를 아는 사람이 쓰면 막는다
     */
    @MessageMapping("/room.chat")
    public synchronized void chat(@Payload ChatMessage message, SimpMessageHeaderAccessor accessor) {
        Room room = currentRoom(accessor);
        String session = accessor.getSessionId();
        String name = Nicknames.current(accessor);
        String content = ChatMessage.content(message.content());
        String answer = room.correctAnswer(session, content);
        if (answer != null) {
            update(room, () -> room.guessed(session), name + "님이 맞혔습니다! 정답: " + answer);
            return;
        }
        if (room.leaksAnswer(session, content)) {
            throw new IllegalArgumentException("제시어가 들어간 채팅은 보낼 수 없습니다.");
        }
        sendChat(room, MessageType.CHAT, name, content);
    }

    /** 퀴즈·타자·암산 대결·라이어 게임: 게임판 입력칸에서 친 답. 퀴즈는 판정을 방 상태로 보내고 오답과 정답이 공개된 동안 친 말은 모두 보게 채팅으로도 보낸다. 라이어 게임은 설명이나 맞혀 보는 제시어다. 나머지는 똑같으면 걸린 시간을 알리고, 오타가 있으면 친 사람에게만 거절로 알린다 */
    @MessageMapping("/room.type")
    public synchronized void type(@Payload TypeRequest request, SimpMessageHeaderAccessor accessor) {
        Room room = currentRoom(accessor);
        String session = accessor.getSessionId();
        String text = ChatMessage.content(request.text());
        if (room.game() == GameType.QUIZ) {
            boolean[] chat = {false};
            update(room, () -> chat[0] = room.answerQuiz(session, text), null);
            if (chat[0]) sendChat(room, MessageType.CHAT, Nicknames.current(accessor), text);
            return;
        }
        if (room.game() == GameType.LIAR) {
            update(room, () -> room.speak(session, text), null);
            return;
        }
        if (!room.typedSentence(session, text)) {
            throw new IllegalArgumentException(room.game() == GameType.MATH ? "틀렸어요. 다시 계산해보세요." : "오타가 있어요. 다시 입력해주세요.");
        }
        String seconds = String.format("%.1f", room.roundElapsed() / 1000.0);
        update(room, () -> room.guessed(session), Nicknames.current(accessor) + "님이 " + seconds + "초 만에 입력했습니다!");
    }

    /** 그림 맞히기: 그리는 사람의 선을 같은 방의 다른 사람에게 그대로 전한다. 방 전체 상태는 보내지 않는다 */
    @MessageMapping("/room.draw")
    public synchronized void draw(@Payload Drawing.Stroke stroke, SimpMessageHeaderAccessor accessor) {
        Room room = currentRoom(accessor);
        String session = accessor.getSessionId();
        Drawing.Stroke clean = room.draw(session, stroke);
        sendToOthers(room, session, "/queue/room-draw", clean);
    }

    /** 알까기·눈싸움: 돌이나 눈덩이를 당겼다 놓았다. 서버가 끝까지 굴린 결과를 방 상태로 보낸다 */
    @MessageMapping("/room.shoot")
    public synchronized void shoot(@Payload ShootRequest request, SimpMessageHeaderAccessor accessor) {
        Room room = currentRoom(accessor);
        update(room, () -> room.shoot(accessor.getSessionId(), request.stone(), request.dx(), request.dy()), null);
    }

    /** 방장이 앉은 사람에게 방장을 넘긴다 */
    @MessageMapping("/room.host")
    public synchronized void host(@Payload SeatRequest request, SimpMessageHeaderAccessor accessor) {
        Room room = currentRoom(accessor);
        String name = room.nameAt(request.seat());
        update(room, () -> room.passHost(accessor.getSessionId(), request.seat()), name + "님이 방장이 되었습니다.");
    }

    /** 접속 중이고 방에 없는 사람을 내 방으로 초대한다. 방 안의 누구나 할 수 있다 */
    @MessageMapping("/room.invite")
    public synchronized void invite(@Payload InviteRequest request, SimpMessageHeaderAccessor accessor) {
        Room room = currentRoom(accessor);
        String from = Nicknames.current(accessor);
        String target = nicknames.sessionOf(request.name());
        if (target == null) {
            throw new IllegalArgumentException("접속 중인 사람이 아닙니다.");
        }
        if (roomBySession.containsKey(target)) {
            throw new IllegalArgumentException(request.name() + "님은 이미 방에 들어가 있습니다.");
        }
        long now = System.currentTimeMillis();
        invitedAt.values().removeIf(at -> now - at >= INVITE_MS);
        if (invitedAt.putIfAbsent(accessor.getSessionId() + ">" + target, now) != null) {
            throw new IllegalArgumentException("방금 초대했습니다. 잠시 뒤에 다시 초대해주세요.");
        }
        sendToSession(target, "/queue/invite", new Invite(room.id, room.summary().title(), room.game(), from));
        sendNotice(room, from + "님이 " + request.name() + "님을 초대했습니다.");
    }

    /** 방장이 준비하지 않는 사람을 관전으로 옮긴다 */
    @MessageMapping("/room.bench")
    public synchronized void bench(@Payload SeatRequest request, SimpMessageHeaderAccessor accessor) {
        Room room = currentRoom(accessor);
        String name = room.nameAt(request.seat());
        update(room, () -> room.bench(accessor.getSessionId(), request.seat()), name + "님을 관전으로 옮겼습니다.");
    }

    /** 관전자가 게임 중에 다음 판 자리를 예약하거나 취소한다 */
    @MessageMapping("/room.reserve")
    public synchronized void reserve(@Payload ReserveRequest request, SimpMessageHeaderAccessor accessor) {
        Room room = currentRoom(accessor);
        update(room, () -> room.reserve(accessor.getSessionId(), request.on()),
                Nicknames.current(accessor) + (request.on() ? "님이 다음 판을 예약했습니다." : "님이 다음 판 예약을 취소했습니다."));
    }

    /** 대기 중에 준비하거나 푼다 */
    @MessageMapping("/room.ready")
    public synchronized void ready(@Payload ReadyRequest request, SimpMessageHeaderAccessor accessor) {
        Room room = currentRoom(accessor);
        update(room, () -> room.setReady(accessor.getSessionId(), request.ready()), null);
    }

    /** 공 합치기: 내 통 모습과 점수. 물리는 클라이언트가 돌린다 */
    @MessageMapping("/room.jar")
    public synchronized void jar(@Payload JarRequest request, SimpMessageHeaderAccessor accessor) {
        Room room = currentRoom(accessor);
        update(room, () -> room.jar(accessor.getSessionId(), request.items(), request.score(), request.over()), null);
    }

    /** 알까기·합 10·반응속도·야추: 내 마우스 포인터와 당기는(합 10은 드래그하는, 야추는 흔들고 빼두는) 모습을 같은 방의 다른 사람에게 그대로 전한다. 방 상태는 바꾸지 않는다 */
    @MessageMapping("/room.pointer")
    public synchronized void pointer(@Payload PointerRequest p, SimpMessageHeaderAccessor accessor) {
        Room room = currentRoom(accessor);
        String session = accessor.getSessionId();
        if (room.game() != GameType.ALKKAGI && room.game() != GameType.SUM10 && room.game() != GameType.REACTION && room.game() != GameType.YACHT) return; // 포인터를 나누는 게임만
        boolean secret = room.secretPull(); // 라운드·실시간은 무슨 수를 노리는지 숨긴다. 포인터만 보인다
        Pointer out = new Pointer(room.nameOf(session), p.x(), p.y(), secret ? -1 : p.stone(), secret ? 0 : p.dx(), secret ? 0 : p.dy(), p.on());
        sendToOthers(room, session, "/queue/room-pointer", out);
    }

    /**
     * 연결이 끊겼다. 대기실이나 관전이면 탭을 닫은(closed) 사람은 CLOSED_GRACE, 그 밖에는 GRACE 뒤에 내보낸다.
     * 게임 중인 플레이어는 닫았어도 GRACE 동안, 없어도 되는 게임이면 끝날 때까지 기다린다.
     * 방에 있었으면 true: 그동안 닉네임을 잡아두고, 내보내거나 돌아왔을 때 이쪽에서 푼다
     */
    public synchronized boolean disconnect(String session, boolean closed) {
        Room room = roomBySession.get(session);
        if (room == null) {
            return false;
        }
        Duration first = closed ? CLOSED_GRACE : GRACE;
        String wait = room.canPlayWithout(session) ? "게임이 끝날 때까지"
                : (room.waitsFor(session, false) ? GRACE : first).toSeconds() + "초 동안";
        update(room, () -> room.disconnect(session), room.nameOf(session) + "님의 연결이 끊겼습니다. " + wait + " 기다립니다.");
        if (room.sessions().isEmpty()) broadcastRooms(); // 목록에서 숨긴다. 요약은 그대로라 update가 보내지 않는다
        Instant now = Instant.now();
        scheduler.schedule(() -> expire(session, now.plus(GRACE)), now.plus(first));
        return true;
    }

    /** 끊긴 사람을 내보낸다. 아직 기다려야 하면 조금 뒤에 다시 본다. 그사이 돌아왔으면 세션 id가 바뀌어 있어서 아무 일도 없다 */
    private synchronized void expire(String session, Instant graceEnd) {
        Room room = roomBySession.get(session);
        if (room == null) {
            return;
        }
        if (room.waitsFor(session, !Instant.now().isBefore(graceEnd))) {
            scheduler.schedule(() -> expire(session, graceEnd), Instant.now().plus(CLOSED_GRACE));
            return;
        }
        String name = room.nameOf(session);
        leave(session);
        releaseName(name, session);
    }

    private void releaseName(String name, String session) {
        nicknames.release(name, session);
        messagingTemplate.convertAndSend("/topic/users", nicknames.list());
    }

    /** 방에서 나간다. 아무도 없는 방은 없앤다 */
    private synchronized void leave(String session) {
        Room room = roomBySession.remove(session);
        if (room == null) {
            return;
        }
        String hostBefore = room.host();
        boolean wasPlaying = room.playing();
        update(room, () -> {
            room.leave(session);
            if (room.isEmpty()) {
                rooms.remove(room.id);
            }
        }, room.nameOf(session) + "님이 나갔습니다.");
        boolean ended = wasPlaying && !room.playing(); // 이 퇴장으로 게임이 끝났으면 새 방장은 update가 알렸다
        if (!ended) noticeNewHost(room, hostBefore);
    }

    public synchronized void rename(String session, String name) {
        Room room = roomBySession.get(session);
        if (room != null) {
            update(room, () -> room.rename(session, name),
                    room.nameOf(session) + "님이 " + name + "(으)로 변경했습니다.");
        }
    }

    public synchronized void broadcastRooms() {
        messagingTemplate.convertAndSend("/topic/rooms", rooms.values().stream()
                .filter(room -> !room.sessions().isEmpty()) // 모두 끊겨 기다리는 중인 방은 숨긴다
                .map(Room::summary)
                .toList());
    }

    /** 방을 바꾸고 새 상태와 알림을 보낸다. action이 거절(예외)되면 아무것도 보내지 않는다 */
    private void update(Room room, Runnable action, String notice) {
        boolean wasPlaying = room.playing();
        long deadlineBefore = room.deadline(), hostByBefore = room.hostBy();
        Room.Summary before = room.summary();
        String hostBefore = room.host();
        action.run();
        room.settle();
        boolean ended = wasPlaying && !room.playing();
        if (ended) {
            room.finish();
        }
        sendViews(room);
        if (!room.summary().equals(before)) {
            broadcastRooms(); // 방 목록에 보이는 게 바뀔 때만 (화살표 연타마다 모두에게 보내지 않게)
        }

        if (notice != null) {
            sendNotice(room, notice);
        }
        if (ended) {
            String draw = room.nobodyLeft() ? "게임이 끝났습니다." : switch (room.game()) {
                case BASEBALL, UPDOWN -> "아무도 맞히지 못하고 끝났습니다.";
                case DRAW, TYPING, MATH, BINGO, SUM10, REACTION, ARROWS, TERRITORY, SHELL, TOWER, PLANETS, YACHT, QUIZ, COLORMIX, PAIRS, TENSEC, SEQUENCE, LIAR, BLACKJACK, RANDOM -> "공동 1등으로 끝났습니다."; // 점수로 겨루는 게임은 화면에도 공동 1등으로 뜬다
                default -> "무승부로 끝났습니다.";
            };
            sendNotice(room, room.winner() == null ? draw : room.winner() + "님이 이겼습니다!" + (room.streak() == null ? "" : " " + room.streak().count() + "연승!"));
            noticeNewHost(room, hostBefore);
        }
        Alkkagi live = room.realtimeAlkkagi();
        if (!wasPlaying && live != null) {
            scheduleAlkkagi(room, live);
        }
        long deadline = room.deadline();
        if (deadline != 0 && deadline != deadlineBefore) {
            scheduler.schedule(() -> timeOut(room, deadline), Instant.ofEpochMilli(deadline));
            if (room.game() == GameType.TERRITORY) {
                scheduleTick(room, deadline);
            }
        }
        long hostBy = room.hostBy();
        if (hostBy != 0 && hostBy != hostByBefore) {
            scheduler.schedule(() -> hostTimeOut(room, hostBy), Instant.ofEpochMilli(hostBy));
        }
    }

    private void scheduleAlkkagi(Room room, Alkkagi match) {
        scheduler.schedule(() -> alkkagiTick(room, match), Instant.now().plusMillis(Alkkagi.TICK_MS));
    }

    /** 실시간 알까기: 같은 판이 진행 중이면 물리를 한 틱 진행한다. 움직이는 돌이 없으면 보내지 않는다 */
    private synchronized void alkkagiTick(Room room, Alkkagi match) {
        if (room.realtimeAlkkagi() != match) {
            return;
        }
        if (match.moving()) {
            guarded(room, () -> update(room, match::tick, null));
        }
        if (room.realtimeAlkkagi() == match) {
            scheduleAlkkagi(room, match);
        }
    }

    private void scheduleTick(Room room, long deadline) {
        scheduler.schedule(() -> tick(room, deadline), Instant.now().plusMillis(Territory.TICK_MS));
    }

    /** 땅따먹기: 판이 그대로면(deadline이 같으면) 한 칸 움직이고 방 사람들에게만 보낸다. 방 목록은 안 바뀌니 안 보낸다 */
    private synchronized void tick(Room room, long deadline) {
        guarded(room, () -> {
            if (room.deadline() != deadline || !room.tick()) {
                return;
            }
            sendViews(room);
            scheduleTick(room, deadline);
        });
    }

    /** 타이머가 게임을 진행하다 예외가 나면 다음 타이머가 예약되지 않아 방이 영영 멈춘다. 그 판을 끝내서 다시 시작할 수 있게 한다 */
    private void guarded(Room room, Runnable job) {
        try {
            job.run();
        } catch (RuntimeException e) {
            log.error("게임을 진행하다 오류 (room={}, game={})", room.id, room.game(), e);
            update(room, room::abort, "오류가 나서 이번 게임을 끝냈습니다.");
        }
    }

    private void sendViews(Room room) {
        for (String session : room.sessions()) {
            sendToSession(session, "/queue/room", room.view(session));
        }
    }

    /** 그사이 돌을 뒀거나 게임이 끝났으면 deadline이 달라져 있다 */
    synchronized void timeOut(Room room, long deadline) {
        if (room.deadline() == deadline) {
            // 시간을 넘겼다는 것은 판에서 보이니 채팅에 남기지 않는다. 그림 맞히기의 정답만 다른 데 나오지 않아 알린다
            String notice = !room.resting() && room.game() == GameType.DRAW ? "정답은 '" + room.currentWord() + "'였습니다." : null;
            guarded(room, () -> update(room, room::timeOut, notice));
        }
    }

    /** 방장이 오래 시작하지 않았다. 그사이 시작했거나 방장이 설정을 바꿨으면 hostBy가 달라져 있다 */
    synchronized void hostTimeOut(Room room, long hostBy) {
        if (room.hostBy() == hostBy) {
            update(room, room::replaceHost, null);
            sendNotice(room, "방장이 오래 시작하지 않아 " + room.nameOf(room.host()) + "님이 방장이 되었습니다.");
        }
    }

    private void noticeNewHost(Room room, String hostBefore) {
        if (room.host() != null && !room.host().equals(hostBefore)) {
            sendNotice(room, room.nameOf(room.host()) + "님이 방장이 되었습니다.");
        }
    }

    private void sendNotice(Room room, String content) {
        sendChat(room, MessageType.NOTICE, null, content);
    }

    private void sendChat(Room room, MessageType type, String sender, String content) {
        ChatMessage message = ChatMessage.of(type, sender, content);
        room.chat.add(message);
        for (String session : room.sessions()) {
            sendToSession(session, "/queue/room-chat", message);
        }
    }

    /** 같은 방의 다른 사람에게만 보낸다 */
    private void sendToOthers(Room room, String session, String destination, Object payload) {
        for (String other : room.sessions()) {
            if (!other.equals(session)) {
                sendToSession(other, destination, payload);
            }
        }
    }

    private void sendToSession(String session, String destination, Object payload) {
        // 로그인이 없어 사용자 이름 대신 세션 id로 보낸다
        SimpMessageHeaderAccessor headers = SimpMessageHeaderAccessor.create(SimpMessageType.MESSAGE);
        headers.setSessionId(session);
        headers.setLeaveMutable(true);
        messagingTemplate.convertAndSendToUser(session, destination, payload, headers.getMessageHeaders());
    }

    private Room currentRoom(SimpMessageHeaderAccessor accessor) {
        Room room = roomBySession.get(accessor.getSessionId());
        if (room == null) {
            throw new IllegalArgumentException("방에 들어가 있지 않습니다.");
        }
        return room;
    }
}
