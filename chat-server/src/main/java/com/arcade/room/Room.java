package com.arcade.room;

import com.arcade.chat.ChatLog;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import java.util.stream.IntStream;
import java.util.stream.Stream;

/**
 * 방 하나. 자리 수는 게임마다 다르고(GameType.seats), 최소 인원이 앉으면 방장이 게임을 시작한다. 관전자는 언제든 드나든다.
 * 방장은 게임 중이 아닐 때 게임을 바꿀 수 있다.
 * 방장은 자리와 상관없어서 관전 중이어도 방장이다.
 * 사람은 세션 id로 구분한다. 동시 접근은 RoomController가 막는다
 */
class Room {

    static final int SPECTATOR = -1;
    static final int MAX_TITLE = 30;
    /** 방장이 시작하기를 기다려 주는 시간. 클라이언트 GameRoom.tsx의 안내(1분)와 같다 */
    static final long HOST_MS = 60_000;

    /** 게임 전체에 시간 하나를 쓰는 게임. 수를 둬도 다시 재지 않는다 */
    private static final Set<GameType> ONE_CLOCK =
            EnumSet.of(GameType.SUM10, GameType.ARROWS, GameType.TERRITORY, GameType.TOWER, GameType.PLANETS);

    /** 첫 판이 시작되기 전, 또는 지난 판을 치운 뒤 */
    private static final Game NONE = new Game() {
        @Override
        public void place(int player, int cell) {
            throw new IllegalArgumentException("아직 게임이 시작되지 않았습니다.");
        }

        @Override
        public void resign(int player) {}

        @Override
        public boolean playing() {
            return false;
        }

        @Override
        public Integer winner() {
            return null;
        }

        @Override
        public int turn() {
            return 0;
        }
    };

    /** 방 목록에 보여줄 정보 */
    record Summary(long id, String title, GameType game, long players, int seats, int spectators, boolean playing) {}

    /** 방에서 이어지는 연승. 게임 종류와 상관없이 센다 */
    record Streak(String name, int count) {}

    /**
     * 방 안의 사람에게 보내는 전체 상태. players는 자리마다 앉은 사람의 닉네임(빈자리 null), seatNames는 자리 이름,
     * host와 winner는 닉네임, me는 내 자리(-1 관전). movers는 추측 게임에서 각 수를 둔 자리.
     * board는 칸마다 0 빈칸 1 흑 2 백, turn은 지금 둘 자리, legal은 둘 수 있는 칸(리버시만).
     * results와 answer는 숫자야구의 판정과 끝난 뒤의 정답.
     * prompt, scores, strokes는 그림 맞히기의 제시어(그리는 사람만 단어, 나머지는 글자 수), 점수, 이번 라운드 그림.
     * 타자·암산 대결은 prompt가 이번 문장(단어 안 글자 사이에 Typing.HIDDEN), scores가 점수(목표 점수는 rules.rounds), answer가 지난 라운드 문장, turn이 -1.
     * 빙고는 board가 내 판(자리마다 다르고 관전자는 빈 배열), scores가 완성한 줄 수, ready가 준비 단계의 준비 여부.
     * table은 원카드 판(자리마다 자기 손패만 보인다). reaction은 반응속도의 이번 라운드 표적,
     * lines는 땅따먹기에서 자리마다 긋는 중인 선(꼭짓점들). cups는 도토리 찾기의 이번 라운드(섞는 순서와 지난 라운드 정답). alkkagi는 알까기 판(돌과 방금 튕긴 수의 움직임). towers는 탑 쌓기에서 자리마다 쌓은 층. jars는 공 합치기에서 자리마다 통. snowball은 눈싸움 판(체력, 바람, 방금 던진 궤적). 반응속도는 movers·results가 라운드마다 맞힌 자리와 반응 시간(ms)이고 scores가 점수.
     * quiz는 퀴즈의 이번 문제(틀린 횟수는 본인 것만).
     * mix는 색 맞추기의 이번 라운드(남의 배합은 공개할 때만).
     * tenSec은 10초 맞추기, sequence는 순서 외우기, liar는 라이어 게임(내 제시어만), blackjack은 블랙잭의 이번 라운드.
     * medley는 랜덤 게임의 점수와 다음 게임. 랜덤 게임이면 game과 rules는 지금 하는(막 끝난) 게임의 것이고, playing은 판 사이에 쉬는 동안 false다.
     * reserved는 다음 판을 예약한 관전자. 게임이 끝나면 자리에 앉지만 지난 판의 참가자는 아니라서, 다음 판이 시작될 때까지 남겨 구분한다. booked는 내가 그중 하나인지.
     * resigned는 지난 판이 기권(퇴장 포함)으로 끝났는지. 마지막 수를 보여줄 필요가 없어 결과를 바로 띄우는 데 쓴다.
     * quit은 자리마다 이번 판에서 기권하거나 나간 사람의 닉네임(없으면 null). 나갔으면 players의 그 자리는 null이다.
     * offline은 연결이 끊겨 기다리는 사람들, turnMs는 이번 차례의 남은 시간(제한이 없으면 null), hostMs는 방장이 바뀌기까지 남은 시간(재지 않으면 null),
     * session은 다시 연결했을 때 자리를 되찾는 본인만의 비밀 값이다 (남에게 보내면 안 된다). 웹소켓 세션 id는 예측할 수 있어 쓰지 않는다
     */
    record View(long id, String title, GameType game, List<String> players, List<String> seatNames, int minPlayers,
                List<String> spectators,
                List<Integer> moves, Map<Integer, String> forbidden, boolean playing, String winner,
                Rules rules, String host, boolean isHost, int me,
                List<Integer> winLine, List<String> offline, Long turnMs, Long hostMs, String session,
                int[] board, int turn, List<Integer> legal, List<Integer> movers, List<String> results, String answer,
                String prompt, List<Integer> scores, List<Drawing.Stroke> strokes, List<Boolean> ready,
                OneCard.Table table, Reaction.Target reaction, Shell.Cups cups, List<List<Integer>> lines, Alkkagi.Table alkkagi, List<Tower.Stack> towers, List<Planets.Jar> jars, Snowball.Table snowball, Quiz.Card quiz, ColorMix.Card mix,
                TenSeconds.Card tenSec, Sequence.Card sequence, Liar.Card liar, Blackjack.Table blackjack, Medley.Card medley, List<Boolean> standby,
                List<String> reserved, boolean booked, boolean resigned, Streak streak, List<String> quit) {}

    final long id;
    final ChatLog chat = new ChatLog(); // 최근 게임방 채팅. 다시 연결한 사람에게 보내 준다
    private String title;
    private GameType game;
    private String[] seats;                                          // 세션 id. 빈자리는 null
    private final Map<String, String> names = new LinkedHashMap<>(); // 방 안의 모두: 세션 id -> 닉네임
    private final Map<String, String> keys = new HashMap<>();        // 세션 id -> 자리를 되찾는 비밀 값. 되찾을 때마다 바뀐다
    private final Set<String> offline = new HashSet<>();             // 연결이 끊겨 자리를 비워둔 세션 id
    private String host; // 세션 id. 처음 들어온 사람이고, 나가면 남은 사람이 이어받는다
    private long hostBy; // 방장이 이때(ms)까지 시작하지 않으면 방장이 넘어간다. 기다리는 사람이 없으면 0
    private Rules rules = Rules.DEFAULT;
    private Game match = NONE;
    private Medley medley; // 랜덤 게임을 하는 중이거나 막 끝났으면. 아니면 null
    private long deadline; // 이번 차례가 끝나는 시각(ms). 제한이 없거나 게임 중이 아니면 0
    private String winner; // 닉네임. 이긴 사람이 자리를 옮기거나 나가도 결과에 남는다
    private final Set<String> standby = new HashSet<>(); // 준비를 누른 세션 id. 방장 말고 앉은 사람이 모두 준비해야 시작한다
    private final Set<String> reserved = new LinkedHashSet<>(); // 다음 판을 예약한 세션 id. 게임이 끝나면 앉고, 다음 판이 시작되면 비운다
    private boolean resigned; // 지난 판이 기권으로 끝났는지
    private int dealt; // 이번 판을 시작한 인원
    private String streaker; // 마지막으로 이긴 사람의 세션 id와 이어서 이긴 판 수. 비기면 끊긴다
    private int wins;
    private final Map<Integer, String> quit = new HashMap<>(); // 이번 판에서 기권하거나 나간 자리와 그때 닉네임. 점수가 높아도 1등이 아니다

    Room(long id, String title, GameType game) {
        this.id = id;
        this.title = title;
        this.game = game;
        this.seats = new String[game.seats.size()];
    }

    /** 새로 들어온다. 플레이어로 들어오면 빈자리에 앉는다 */
    void enter(String session, String name, boolean spectate) {
        if (!spectate && full()) {
            throw new IllegalArgumentException("자리가 없습니다. 관전은 할 수 있어요.");
        }
        if (!spectate && playing()) {
            throw new IllegalArgumentException("게임 중에는 관전으로만 들어올 수 있습니다.");
        }
        names.put(session, name);
        keys.put(session, UUID.randomUUID().toString());
        if (host == null) {
            host = session;
        }
        if (!spectate) {
            moveTo(session, Arrays.asList(seats).indexOf(null));
        }
    }

    /** 방 안에서 자리를 옮긴다. seat는 0부터, -1은 관전 */
    void moveTo(String session, int seat) {
        int current = seatOf(session);
        if (seat < SPECTATOR || seat >= seats.length || seat == current) {
            throw new IllegalArgumentException("옮길 수 없는 자리입니다.");
        }
        // 여럿이 하는 게임은 누가 나가도 계속되니, 게임 중에는 빈자리에도 앉을 수 없다
        if (playing() && (current != SPECTATOR || seat != SPECTATOR)) {
            throw new IllegalArgumentException("게임 중에는 자리를 옮길 수 없습니다.");
        }
        if (seat != SPECTATOR && seats[seat] != null) {
            throw new IllegalArgumentException("이미 다른 사람이 있는 자리입니다.");
        }
        if (current != SPECTATOR) {
            seats[current] = null;
        }
        standby.remove(session);
        reserved.remove(session);
        if (session.equals(host)) hostBy = 0; // 방장이 자리에 있다
        if (seat != SPECTATOR) {
            seats[seat] = session;
            match = NONE; // 앉은 사람이 바뀌었으니 지난 판은 치운다
            medley = null;
            reserved.clear();
            winner = null;
        }
    }

    /** 게임 중에 플레이어가 나가면 기권이다. 둘이 하면 남은 사람이 이기고, 여럿이 하는 게임은 나머지가 계속한다 */
    void leave(String session) {
        int seat = seatOf(session);
        if (seat != SPECTATOR) {
            if (match.playing()) {
                resign(seat);
            }
            seats[seat] = null;
        }
        if (medley != null) medley.leave(session);
        names.remove(session);
        keys.remove(session);
        if (session.equals(streaker)) {
            streaker = null;
            wins = 0;
        }
        offline.remove(session);
        standby.remove(session);
        reserved.remove(session);
        if (session.equals(host)) {
            hostBy = 0;
            // 연결된 사람 중에서 플레이어가 먼저, 없으면 가장 먼저 들어온 관전자. 모두 끊겼으면 끊긴 사람 중에서
            host = Stream.concat(Stream.of(seats), names.keySet().stream())
                    .filter(Objects::nonNull)
                    .sorted(Comparator.comparing(offline::contains)) // 안정 정렬이라 위 순서는 유지된다
                    .findFirst().orElse(null);
        }
    }

    /** 자리에 앉은 채로 기권한다. 여럿이 하는 게임은 나머지가 계속한다 */
    void resign(String session) {
        int seat = playerSeat(session);
        if (!match.playing()) {
            throw new IllegalArgumentException("게임 중이 아닙니다.");
        }
        resign(seat);
    }

    private void resign(int seat) {
        boolean theirTurn = match.turn() == seat;
        match.resign(seat);
        quit.put(seat, names.get(seats[seat]));
        resigned = !match.playing();
        recordWinner();
        // 게임이 마감을 정하면(deadline) 기권으로 라운드가 넘어가 마감이 바뀌었을 수 있다
        if (!match.playing() || theirTurn || match.deadline() != 0) {
            startTurn();
        }
    }

    /** 연결이 끊겼다. 자리와 방장은 그대로 두고 기다린다 */
    void disconnect(String session) {
        offline.add(session);
    }

    /** 게임 중인 플레이어이고, 없어도 남을 기다리게 하지 않는 게임(혼자서도 하고 차례가 없는 게임)인지 */
    boolean canPlayWithout(String session) {
        return playing() && seatOf(session) != SPECTATOR && game.minPlayers == 1 && match.turn() < 0;
    }

    /** 끊긴 사람의 자리를 더 비워둘지. graceOver는 기본으로 기다리는 시간이 지났는지. 모두 끊겼으면 게임이 끝날 때까지는 기다리지 않는다 */
    boolean waitsFor(String session, boolean graceOver) {
        if (!playing() || seatOf(session) == SPECTATOR) return false;
        return !graceOver || canPlayWithout(session) && !sessions().isEmpty();
    }

    /** 다시 연결한 사람이 새 세션으로 자리를 이어받는다 */
    void resume(String oldSession, String session, String name) {
        rename(oldSession, name);
        names.put(session, names.remove(oldSession));
        keys.remove(oldSession);
        keys.put(session, UUID.randomUUID().toString());
        offline.remove(oldSession);
        if (medley != null) medley.resume(oldSession, session);
        int seat = seatOf(oldSession);
        if (seat != SPECTATOR) {
            seats[seat] = session;
        }
        if (reserved.remove(oldSession)) {
            reserved.add(session);
        }
        if (standby.remove(oldSession)) {
            standby.add(session);
        }
        if (oldSession.equals(host)) {
            host = session;
        }
        if (oldSession.equals(streaker)) {
            streaker = session;
        }
    }

    void rename(String session, String name) {
        String before = names.replace(session, name);
        if (Objects.equals(before, winner)) {
            winner = name;
        }
    }

    void place(String session, int cell) {
        int seat = playerSeat(session), turn = match.turn();
        match.place(seat, cell);
        // 원카드는 차례가 아니어도 외치니, 지금 차례의 시간을 다시 재지 않는다
        if (match instanceof OneCard && cell == OneCard.CALL && match.playing() && match.turn() == turn) return;
        played();
    }

    /** 알까기는 내 돌 stone을, 눈싸움은 눈덩이를(stone은 안 쓴다) (dx, dy)만큼 당겼다 놓는다 */
    void shoot(String session, int stone, double dx, double dy) {
        if (!(match instanceof Alkkagi) && !(match instanceof Snowball)) {
            throw new IllegalArgumentException("당겨서 쏘는 게임이 아닙니다.");
        }
        int seat = playerSeat(session);
        if (match instanceof Snowball s) s.shoot(seat, dx, dy);
        else ((Alkkagi) match).shoot(seat, stone, dx, dy);
        played();
    }

    void jar(String session, List<Integer> items, int score, boolean over) {
        if (!(match instanceof Planets pl)) {
            throw new IllegalArgumentException("공 합치기가 아닙니다.");
        }
        int seat = playerSeat(session);
        pl.report(seat, items, score, over);
        played();
    }

    /** 땅따먹기에서 모두 한 칸씩 움직인다. 게임이 끝났으면 false */
    boolean tick() {
        if (!(match instanceof Territory t) || !match.playing()) return false;
        t.tick();
        return true;
    }

    /** 라운드·실시간 알까기면 당기는 모습을 남에게 보이지 않는다 (포인터만 보인다). 턴제는 보여준다 */
    boolean secretPull() {
        return match instanceof Alkkagi a && a.turn() < 0 && match.playing();
    }

    /** 실시간 알까기 판이면 그 판. 컨트롤러가 TICK_MS마다 물리를 진행할 때 같은 판인지 확인하는 데 쓴다 */
    Alkkagi realtimeAlkkagi() {
        return match instanceof Alkkagi a && a.realtime() && match.playing() ? a : null;
    }

    /** 시간 안에 두지 못했다. 보통은 대신 두고, 그림 맞히기는 다음 라운드로 넘어간다. 랜덤 게임에서 쉬는 중이었으면 다음 판을 시작한다 */
    void timeOut() {
        if (resting()) {
            List<String> seated = seated();
            if (medley.current() != null) Collections.rotate(seated, -1);
            deal(seated, medley.begin());
            return;
        }
        match.timeOut();
        played();
    }

    /** 게임을 진행하다 오류가 났다. 방이 멈추지 않게 판을 치운다 */
    void abort() {
        match = NONE;
        medley = null;
        winner = null;
        deadline = 0;
    }

    /** 시작. 앉은 사람을 앞자리부터 채우고, 같은 사람들끼리 이어서 하면 순서를 한 칸씩 돌린다 */
    void start(String session) {
        requireHostBeforeGame(session);
        List<String> seated = seated();
        if (seated.size() < game.minPlayers) {
            throw new IllegalArgumentException(game.minPlayers + "명 이상 앉아야 시작할 수 있습니다.");
        }
        if (seated.stream().anyMatch(offline::contains)) {
            throw new IllegalArgumentException("연결이 끊긴 사람이 있습니다.");
        }
        if (seated.stream().anyMatch(s -> !s.equals(host) && !standby.contains(s))) {
            throw new IllegalArgumentException("모두 준비해야 시작할 수 있습니다.");
        }
        if (match != NONE) {
            Collections.rotate(seated, -1);
        }
        standby.clear();
        reserved.clear();
        medley = null;
        if (game == GameType.RANDOM) {
            medley = new Medley(rules, seated.size(), ThreadLocalRandom.current());
            dealt = seated.size();
            match = NONE;
            winner = null;
            startTurn();
        } else {
            deal(seated, game);
        }
    }

    /** 앉은 사람을 앞자리부터 채우고 한 판을 시작한다 */
    private void deal(List<String> seated, GameType type) {
        quit.clear();
        resigned = false;
        dealt = seated.size();
        Arrays.fill(seats, null);
        for (int i = 0; i < seated.size(); i++) {
            seats[i] = seated.get(i);
        }
        match = type.create(shownRules(), seated.size());
        winner = null;
        deadline = 0;
        startTurn();
    }

    /**
     * 랜덤 게임에서 한 판이 끝났으면 점수를 주고 쉰다. 마지막 판이었거나 혼자 남았으면 랜덤 게임을 끝낸다.
     * 판은 여러 길로 끝나니(수, 기권, 퇴장, 시간) 방이 바뀔 때마다 컨트롤러가 부른다
     */
    void settle() {
        if (waitingForHost().isEmpty()) hostBy = 0;
        else if (hostBy == 0) hostBy = System.currentTimeMillis() + HOST_MS;
        if (!medleyOn() || match.playing()) return;
        int players = seated().size();
        if (!medley.onBreak()) {
            medley.award(seats, Medley.points(match, dealt, quit.keySet()));
            if (!medley.lastRound() && players >= game.minPlayers) medley.rest(players, Medley.BREAK_MS);
        }
        if (medley.onBreak() && players >= game.minPlayers) {
            medley.recheck(players);
        } else {
            medley.end(seated());
            List<String> top = medley.top();
            winner = top.size() == 1 ? names.get(top.get(0)) : null;
        }
        startTurn();
    }

    private boolean medleyOn() {
        return medley != null && !medley.over();
    }

    /** 랜덤 게임에서 다음 판을 기다리는 중인지 */
    boolean resting() {
        return medleyOn() && medley.onBreak();
    }

    /** 화면에 보이는 게임. 랜덤 게임이면 지금 하거나 막 끝난 게임이고, 첫 판 전에는 RANDOM */
    private GameType shown() {
        return medley != null && medley.current() != null ? medley.current() : game;
    }

    private Rules shownRules() {
        return shown() == game ? rules : Medley.rulesFor(shown());
    }

    private List<String> seated() {
        return new ArrayList<>(Stream.of(seats).filter(Objects::nonNull).toList());
    }

    /** 게임을 바꾼다. 자리가 줄면 앞자리부터 남기고 나머지는 관전으로 간다 */
    void changeGame(String session, GameType game) {
        requireHostBeforeGame(session);
        if (game == null) {
            throw new IllegalArgumentException("게임을 선택하세요.");
        }
        List<String> seated = Stream.of(seats).filter(Objects::nonNull).toList();
        this.game = game;
        seats = new String[game.seats.size()];
        for (int i = 0; i < Math.min(seated.size(), seats.length); i++) {
            seats[i] = seated.get(i);
        }
        match = NONE;
        medley = null;
        winner = null;
        reserved.clear();
        standby.retainAll(Arrays.asList(seats)); // 준비는 그대로 두고, 자리가 줄어 관전으로 간 사람만 푼다
        hostBy = 0; // 방장이 자리에 있다. 기다리는 시간을 처음부터 다시 잰다
    }

    /** 준비하거나 푼다. 게임 밖에서 앉은 사람만. 방장은 시작 버튼을 누르니 준비하지 않는다 */
    void setReady(String session, boolean ready) {
        if (playing()) {
            throw new IllegalArgumentException("게임 중입니다.");
        }
        if (seatOf(session) == SPECTATOR || session.equals(host)) {
            throw new IllegalArgumentException("앉은 사람만 준비할 수 있습니다.");
        }
        if (ready) standby.add(session);
        else standby.remove(session);
    }

    /** 방장이 게임 중이 아닐 때 앉은 사람에게 방장을 넘긴다 */
    void passHost(String session, int seat) {
        requireHostBeforeGame(session);
        if (nameAt(seat) == null || seats[seat].equals(host)) {
            throw new IllegalArgumentException("방장을 넘길 수 없는 자리입니다.");
        }
        if (offline.contains(seats[seat])) {
            throw new IllegalArgumentException("연결이 끊긴 사람에게는 넘길 수 없습니다.");
        }
        host = seats[seat];
        hostBy = 0;
        standby.remove(host); // 방장은 준비하지 않는다
    }

    /**
     * 준비하고 방장이 시작하기를 기다리는 사람들. 인원이 모자라면 방장도 시작할 수 없으니 비어 있다.
     * 다만 방장이 관전 중이고 앉은 사람이 모두 준비했으면 모자라도 기다리는 것으로 친다
     */
    private List<String> waitingForHost() {
        List<String> seated = seated();
        if (playing()) return List.of();
        List<String> ready = seated.stream().filter(s -> standby.contains(s) && !offline.contains(s)).toList();
        boolean hostWatching = seatOf(host) == SPECTATOR && ready.size() == seated.size();
        return seated.size() >= game.minPlayers || hostWatching ? ready : List.of();
    }

    /** 방장이 HOST_MS 동안 시작하지 않았다. 기다리던 사람 중 아무나 방장이 된다 */
    void replaceHost() {
        List<String> waiting = waitingForHost();
        host = waiting.get(ThreadLocalRandom.current().nextInt(waiting.size()));
        hostBy = 0; // 새 방장도 시간을 다 받는다. 지난 방장의 것을 물려받지 않는다
        standby.remove(host); // 방장은 준비하지 않는다
    }

    /** 방장이 준비하지 않는 사람을 관전으로 옮긴다 */
    void bench(String session, int seat) {
        requireHostBeforeGame(session);
        if (nameAt(seat) == null || seats[seat].equals(host)) {
            throw new IllegalArgumentException("옮길 수 없는 자리입니다.");
        }
        if (standby.contains(seats[seat])) {
            throw new IllegalArgumentException("준비한 사람은 옮길 수 없습니다.");
        }
        reserved.remove(seats[seat]);
        seats[seat] = null;
        hostBy = 0;
    }

    /** 관전자가 게임 중에 다음 판 자리를 예약하거나 취소한다. 빈자리 수만큼만 받는다 */
    void reserve(String session, boolean on) {
        if (!playing()) {
            throw new IllegalArgumentException("게임 중에만 예약할 수 있습니다.");
        }
        if (seatOf(session) != SPECTATOR) {
            throw new IllegalArgumentException("관전 중에만 예약할 수 있습니다.");
        }
        if (!on) {
            reserved.remove(session);
        } else if (!reserved.contains(session)) {
            if (Stream.of(seats).filter(Objects::isNull).count() <= reserved.size()) {
                throw new IllegalArgumentException("다음 판에 남은 자리가 없습니다.");
            }
            reserved.add(session);
        }
    }

    /** 게임이 막 끝났을 때 한 번 부른다. 1등이 방장이 되고, 예약한 사람이 빈자리에 앉는다 (지난 판은 결과를 보게 남겨둔다) */
    void finish() {
        recordWinner(); // 실시간 알까기는 물리가 도는 중에 끝나서 여기서 처음 기록된다
        countStreak();
        List<String> first = firstPlace();
        if (!first.isEmpty()) {
            host = first.get(ThreadLocalRandom.current().nextInt(first.size()));
        }
        for (String session : reserved) {
            seats[Arrays.asList(seats).indexOf(null)] = session;
        }
    }

    /** 혼자 한 판은 세지 않는다. 랜덤 게임은 최종 우승 한 번으로 센다 */
    private void countStreak() {
        if (dealt < 2) return;
        String won = medley != null ? (medley.top().size() == 1 ? medley.top().get(0) : null)
                : match.winner() != null ? seats[match.winner()] : null;
        wins = won == null ? 0 : won.equals(streaker) ? wins + 1 : 1;
        streaker = won;
    }

    /** 2연승부터. 아니면 null */
    Streak streak() {
        return wins < 2 ? null : new Streak(names.get(streaker), wins);
    }

    /** 1등인 사람들. 점수로 겨루는 게임만 여럿일 수 있고, 무승부거나 1등의 연결이 끊겼으면 비어 있다 */
    private List<String> firstPlace() {
        if (medley != null) return medley.top().stream().filter(s -> !offline.contains(s)).toList();
        List<Integer> scores = match.scores();
        List<Integer> in = IntStream.range(0, scores.size()).filter(p -> !quit.containsKey(p)).boxed().toList();
        int best = in.stream().mapToInt(scores::get).max().orElse(0);
        List<Integer> top = match.winner() != null ? List.of(match.winner()) : in.stream().filter(p -> scores.get(p) == best).toList();
        return top.stream().map(p -> seats[p]).filter(s -> s != null && !offline.contains(s)).toList();
    }

    /** 그 자리에 앉은 사람의 닉네임. 빈자리면 null */
    String nameAt(int seat) {
        return seat >= 0 && seat < seats.length && seats[seat] != null ? names.get(seats[seat]) : null;
    }

    /** 방 제목을 검사해 다듬는다. 방을 만들 때와 바꿀 때 같이 쓴다 */
    static String cleanTitle(String title) {
        String t = title == null ? "" : title.trim();
        if (t.isEmpty() || t.length() > MAX_TITLE) {
            throw new IllegalArgumentException("방 제목은 1~" + MAX_TITLE + "자로 입력하세요.");
        }
        return t;
    }

    /** 방 제목은 방장이 언제든(게임 중에도) 바꾼다 */
    void retitle(String session, String title) {
        requireHost(session);
        this.title = cleanTitle(title);
    }

    void changeRules(String session, Rules rules) {
        requireHostBeforeGame(session);
        rules.validate();
        this.rules = rules;
        hostBy = 0;
    }

    /** 그림 맞히기나 퀴즈에서 이 채팅이 정답이면 그 답, 아니면 null */
    String correctAnswer(String session, String text) {
        if (match instanceof Quiz q) return q.isAnswer(seatOf(session), text) ? q.answerText() : null;
        return match instanceof Drawing d && d.isAnswer(seatOf(session), text) ? d.word() : null;
    }

    /**
     * 그림 맞히기나 라이어 게임에서 채팅이 제시어를 흘리는지. 그림 맞히기는 정답 그대로가 아닌데 제시어가 들어 있으면 막는다.
     * 그리는 사람·관전자뿐 아니라 맞히는 사람이 "고양이인가?"처럼 쳐도 다른 사람에게 답이 보이기 때문이다
     */
    boolean leaksAnswer(String session, String text) {
        if (match instanceof Liar l) return l.leaks(seatOf(session), text);
        return match instanceof Drawing d && d.mentions(text) && !d.isAnswer(seatOf(session), text);
    }

    /** 퀴즈 입력칸에 친 글. 채팅으로도 보여줄 것이면 true이고, 틀렸다는 안내는 그 사람의 화면(Quiz.Card)에만 나온다 */
    boolean answerQuiz(String session, String text) {
        if (!(match instanceof Quiz q)) {
            throw new IllegalArgumentException("퀴즈가 아닙니다.");
        }
        boolean chat = q.answer(playerSeat(session), text);
        played();
        return chat;
    }

    /** 라이어 게임 입력칸에 쓴 설명이나 라이어가 맞혀 보는 제시어 */
    void speak(String session, String text) {
        if (!(match instanceof Liar l)) {
            throw new IllegalArgumentException("라이어 게임이 아닙니다.");
        }
        l.speak(playerSeat(session), text);
        played();
    }

    /** 타자 대결에서 이 채팅이 문장과 똑같은지. 보여준 문장을 복사해서 붙여넣었으면 거절한다 */
    boolean typedSentence(String session, String text) {
        if (!(match instanceof Typing t)) return false;
        if (t.pasted(text)) {
            throw new IllegalArgumentException("문장을 복사해서 붙여넣을 수 없습니다. 직접 입력해주세요.");
        }
        return t.isAnswer(seatOf(session), text);
    }

    /** 타자 대결에서 이번 라운드가 시작된 뒤 지난 시간(ms) */
    long roundElapsed() {
        return match instanceof Typing t ? t.elapsed() : 0;
    }

    /** 그림 맞히기·퀴즈에서 채팅으로 맞혔거나, 타자 대결에서 먼저 쳤다 */
    void guessed(String session) {
        int seat = seatOf(session);
        if (match instanceof Typing t) {
            t.typed(seat);
        } else if (match instanceof Quiz q) {
            q.solved(seat);
        } else {
            ((Drawing) match).guessed(seat);
        }
        played();
    }

    /** 그리는 사람의 선 한 조각을 받는다. 다른 사람에게 보낼 검사된 조각을 돌려준다 */
    Drawing.Stroke draw(String session, Drawing.Stroke stroke) {
        if (!(match instanceof Drawing d)) {
            throw new IllegalArgumentException("그림 맞히기 게임이 아닙니다.");
        }
        return d.draw(seatOf(session), stroke);
    }

    /** 합 10에서 방금 판을 섞었거나 새 판을 줬으면 그 일. 한 번 꺼내면 사라진다 */
    SumTen.Event sumEvent() {
        return match instanceof SumTen s ? s.takeEvent() : null;
    }

    /** 그림 맞히기의 이번 제시어. 시간이 끝났을 때 알려주는 데 쓴다 */
    String currentWord() {
        return match instanceof Drawing d ? d.word() : match instanceof Typing t ? t.sentence() : null;
    }

    boolean isEmpty() {
        return names.isEmpty();
    }

    /** 게임 중인지. 랜덤 게임은 판 사이에 쉬는 동안에도 게임 중이다 */
    boolean playing() {
        return match.playing() || medleyOn();
    }

    /** 지금 하는 게임. 랜덤 게임 중이면 이번 판의 게임이고, 끝나면 다시 고른 게임 */
    GameType game() {
        return medleyOn() ? shown() : game;
    }

    /** 이긴 사람의 닉네임. 진행 중이거나 무승부면 null */
    String winner() {
        return winner;
    }

    /** 겨룬 사람 없이 끝났는지: 모두 기권했거나(혼자 하다 그만둠) 판을 치웠다. 공동 1등이나 무승부가 아니다 */
    boolean nobodyLeft() {
        return match == NONE || quit.size() >= dealt;
    }

    /** 비밀 값(View.session)의 주인인 세션 id. 이 방 사람이 아니면 null */
    String sessionOf(String key) {
        return keys.entrySet().stream().filter(e -> e.getValue().equals(key)).map(Map.Entry::getKey).findFirst().orElse(null);
    }

    /** 방장의 세션 id */
    String host() {
        return host;
    }

    long deadline() {
        return deadline;
    }

    long hostBy() {
        return hostBy;
    }

    boolean isOffline(String session) {
        return offline.contains(session);
    }

    /** 지금 둘 사람의 닉네임. 차례가 없는 게임이면 null */
    String turnName() {
        return match.turn() < 0 || !match.playing() ? null : names.get(seats[match.turn()]);
    }

    String nameOf(String session) {
        return names.get(session);
    }

    /** 지금 연결되어 있는 사람들 */
    List<String> sessions() {
        return names.keySet().stream().filter(s -> !offline.contains(s)).toList();
    }

    Summary summary() {
        long players = Stream.of(seats).filter(Objects::nonNull).count();
        return new Summary(id, title, game, players, seats.length, names.size() - (int) players, playing());
    }

    View view(String session) {
        int seat = reserved.contains(session) ? SPECTATOR : seatOf(session); // 예약해서 막 앉은 사람은 지난 판에서는 관전자다
        List<String> spectators = names.entrySet().stream()
                .filter(e -> seatOf(e.getKey()) == SPECTATOR)
                .map(Map.Entry::getValue)
                .toList();
        List<String> players = Stream.of(seats).map(s -> s == null ? null : names.get(s)).toList();
        return new View(id, title, shown(), players, shown().seats, game.minPlayers, spectators,
                match.moves(), match.forbidden(),
                match.playing(), winner, shownRules(), names.get(host), session.equals(host), seatOf(session),
                match.winLine(), offline.stream().map(names::get).toList(),
                deadline == 0 ? null : Math.max(0, deadline - System.currentTimeMillis()),
                hostBy == 0 ? null : Math.max(0, hostBy - System.currentTimeMillis()), keys.get(session),
                match instanceof Bingo b ? b.boardFor(seat) : match.board(),
                match.turn(),
                match.legal(), match.movers(),
                match.results(),
                match.answer(),
                match instanceof Drawing d ? d.prompt(seat) : match instanceof Typing t ? t.prompt() : null,
                match.scores(),
                match instanceof Drawing d ? d.strokes() : List.of(),
                match instanceof Bingo b ? b.ready() : List.of(),
                match instanceof OneCard o ? o.table(seat) : null,
                match instanceof Reaction r ? r.target() : null,
                match instanceof Shell sh ? sh.cups() : null,
                match instanceof Territory tr ? tr.lines() : List.of(),
                match instanceof Alkkagi a ? a.table() : null,
                match instanceof Tower tw ? tw.stacks() : List.of(),
                match instanceof Planets pl ? pl.jars() : List.of(),
                match instanceof Snowball sb ? sb.table() : null,
                match instanceof Quiz q ? q.card(seat) : null,
                match instanceof ColorMix m ? m.card(seat) : null,
                match instanceof TenSeconds ts ? ts.card(seat) : null,
                match instanceof Sequence sq ? sq.card() : null,
                match instanceof Liar l ? l.card(seat) : null,
                match instanceof Blackjack bj ? bj.table() : null,
                medley == null ? null : medley.card(seats, rules),
                Stream.of(seats).map(s -> s != null && standby.contains(s)).toList(),
                reserved.stream().map(names::get).toList(), reserved.contains(session), resigned, streak(),
                IntStream.range(0, seats.length).mapToObj(quit::get).toList());
    }

    /** 수를 둔 뒤: 이겼으면 적어두고 다음 차례의 시간을 잰다 */
    private void played() {
        recordWinner();
        startTurn();
    }

    private void startTurn() {
        if (resting()) {
            deadline = medley.breakUntil();
            return;
        }
        GameType game = shown();
        Rules rules = shownRules();
        if (match.deadline() != 0) {
            // 반응속도·도토리 찾기·퀴즈·색 맞추기 같은 게임은 라운드마다, 짝 맞추기는 틀린 카드를, 야추는 대신 굴린 눈을 보여줄 때 게임이 마감을 정한다
            deadline = match.playing() ? match.deadline() : 0;
            return;
        }
        if (ONE_CLOCK.contains(game)) {
            if (!match.playing()) deadline = 0;
            else if (deadline == 0) deadline = System.currentTimeMillis() + rules.drawSeconds() * 1000L;
            return;
        }
        int seconds = game == GameType.DRAW || game == GameType.TYPING || game == GameType.MATH ? rules.drawSeconds() : rules.turnSeconds();
        deadline = match.playing() && match.timed() && seconds > 0 ? System.currentTimeMillis() + seconds * 1000L : 0;
    }

    private void recordWinner() {
        if (winner == null && match.winner() != null && (medley == null || medleyOn())) { // 끝난 랜덤 게임은 최종 우승자가 이미 정해졌다
            winner = names.get(seats[match.winner()]);
        }
    }

    private boolean full() {
        return Stream.of(seats).allMatch(Objects::nonNull);
    }

    private int seatOf(String session) {
        int seat = Arrays.asList(seats).indexOf(session);
        return seat < 0 ? SPECTATOR : seat;
    }

    /** 앉은 사람의 자리. 관전자면 거절한다 */
    private int playerSeat(String session) {
        int seat = seatOf(session);
        if (seat == SPECTATOR) {
            throw new IllegalArgumentException("관전 중에는 할 수 없습니다.");
        }
        return seat;
    }

    private void requireHost(String session) {
        if (!session.equals(host)) {
            throw new IllegalArgumentException("방장만 할 수 있습니다.");
        }
    }

    private void requireHostBeforeGame(String session) {
        requireHost(session);
        if (playing()) {
            throw new IllegalArgumentException("게임 중에는 할 수 없습니다.");
        }
    }
}
