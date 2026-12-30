package com.arcade.room;

import com.arcade.chat.Nicknames;

import java.net.URI;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketHttpHeaders;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.client.standard.StandardWebSocketClient;
import org.springframework.web.socket.handler.TextWebSocketHandler;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** 서버를 띄우고 웹소켓으로 확인한다. 게임 규칙은 RoomCheck가 보고, 여기서는 연결·권한·타이머만 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class ServerTest {

    @Value("${local.server.port}")
    int port;
    @Autowired
    Nicknames nicknames;
    @Autowired
    RoomController rooms;

    /** STOMP 프레임을 글자 그대로 주고받는 클라이언트. 규칙에 어긋난 프레임도 보낼 수 있다 */
    class Client extends TextWebSocketHandler {
        final BlockingQueue<String> inbox = new LinkedBlockingQueue<>();
        final WebSocketSession socket;
        final String joined;

        Client(String name) throws Exception {
            this(name, "page-" + name, "browser-" + name);
        }

        Client(String name, String page, String browser) throws Exception {
            socket = new StandardWebSocketClient().execute(this, new WebSocketHttpHeaders(), URI.create("ws://localhost:" + port + "/ws")).get(5, TimeUnit.SECONDS);
            frame("CONNECT", "accept-version:1.2\nhost:localhost", "");
            await("CONNECTED");
            for (String d : new String[] {"/topic/public", "/user/queue/joined", "/user/queue/room", "/user/queue/errors"}) {
                frame("SUBSCRIBE", "id:" + d + "\ndestination:" + d, "");
            }
            send("/app/chat.join", "{\"sender\":\"" + name + "\",\"page\":\"" + page + "\",\"browser\":\"" + browser + "\"}");
            joined = await("/queue/joined");
        }

        @Override
        protected void handleTextMessage(WebSocketSession session, TextMessage message) {
            inbox.add(message.getPayload());
        }

        @Override
        public void afterConnectionClosed(WebSocketSession session, CloseStatus status) {
            inbox.add("CLOSED");
        }

        void frame(String command, String headers, String body) throws Exception {
            socket.sendMessage(new TextMessage(command + "\n" + headers + "\n\n" + body + "\0"));
        }

        void send(String destination, String body) throws Exception {
            frame("SEND", "destination:" + destination, body);
        }

        /** 이 글이 든 프레임이 올 때까지 읽는다 */
        String await(String text) throws Exception {
            for (String f; (f = inbox.poll(5, TimeUnit.SECONDS)) != null; ) {
                if (f.contains(text)) return f;
            }
            throw new AssertionError("오지 않음: " + text);
        }
    }

    private static String key(String view) {
        Matcher m = Pattern.compile("\"session\":\"([^\"]+)\"").matcher(view);
        assertTrue(m.find(), view);
        return m.group(1);
    }

    @Test
    void 브로커로_직접_보낸_가짜_메시지는_배달되지_않는다() throws Exception {
        Client victim = new Client("피해자"), attacker = new Client("공격자");
        attacker.frame("MESSAGE", "destination:/topic/public\nsubscription:x\nmessage-id:1", "{\"type\":\"CHAT\",\"sender\":\"피해자\",\"content\":\"가짜\"}");
        attacker.send("/app/chat.send", "{\"type\":\"CHAT\",\"content\":\"진짜\"}");
        assertFalse(victim.await("\"type\":\"CHAT\"").contains("가짜"));
    }

    @Test
    void 끊긴_자리는_비밀_값으로만_되찾는다() throws Exception {
        Client host = new Client("방장");
        host.send("/app/room.create", "{\"title\":\"방\",\"game\":\"TOWER\"}");
        String key = key(host.await("\"title\":\"방\""));

        Client thief = new Client("도둑");
        thief.send("/app/room.resume", "{\"session\":\"" + nicknames.sessionOf("방장") + "\",\"newTab\":false}");
        assertTrue(thief.await("/queue/room").endsWith("null\0"), "세션 id로는 못 뺏음");

        host.socket.close();
        Client back = new Client("돌아온방장");
        back.send("/app/room.resume", "{\"session\":\"" + key + "\",\"newTab\":false}");
        String view = back.await("\"title\":\"방\"");
        assertTrue(view.contains("\"isHost\":true") && view.contains("\"me\":0"), view);
        assertFalse(key.equals(key(view)), "비밀 값은 한 번만 쓴다");
    }

    @Test
    void 방에서_새로고침하면_쓰던_닉네임으로_바로_돌아온다() throws Exception {
        Client watcher = new Client("구경꾼");
        Client before = new Client("새로고침", "p1", "b1");
        before.send("/app/room.create", "{\"title\":\"새로고침방\",\"game\":\"TOWER\"}");
        String key = key(before.await("\"title\":\"새로고침방\""));
        before.socket.close(CloseStatus.GOING_AWAY);
        watcher.await("새로고침님이 퇴장했습니다.");

        assertFalse(new Client("새로고침", "p9", "b9").joined.contains("새로고침"), "남은 못 뺏음");
        Client after = new Client("새로고침", "p2", "b1");
        assertTrue(after.joined.contains("\"sender\":\"새로고침\""), after.joined);
        after.send("/app/room.resume", "{\"session\":\"" + key + "\",\"newTab\":false}");
        after.await("\"title\":\"새로고침방\"");
        after.send("/app/chat.send", "{\"type\":\"CHAT\",\"content\":\"왔다\"}");
        after.await("왔다");
        assertNotNull(nicknames.sessionOf("새로고침"), "자리를 되찾아도 이어받은 닉네임은 풀리지 않는다");
    }

    @Test
    void 서버가_끊긴_줄_모를_때_다시_연결해도_닉네임이_그대로다() throws Exception {
        Client before = new Client("재연결", "p1", "b1");
        assertFalse(new Client("재연결", "p2", "b1").joined.contains("재연결"), "같은 브라우저라도 다른 탭이 쓰는 중이면 못 뺏음");
        Client after = new Client("재연결", "p1", "b1");
        assertTrue(after.joined.contains("\"sender\":\"재연결\""), after.joined);

        before.socket.close(); // 뒤늦게 정리되는 이전 연결
        for (String f; (f = after.inbox.poll(1, TimeUnit.SECONDS)) != null; ) {
            assertFalse(f.contains("재연결님이 퇴장"), f);
        }
        assertNotNull(nicknames.sessionOf("재연결"));
        assertTrue(nicknames.list().contains("재연결"));
    }

    @Test
    void 도배하면_넘친_만큼_버린다() throws Exception {
        Client flood = new Client("도배");
        for (int i = 0; i < 300; i++) flood.send("/app/chat.send", "{\"type\":\"CHAT\",\"content\":\"도배" + i + "\"}");
        int got = 0;
        for (String f; (f = flood.inbox.poll(1, TimeUnit.SECONDS)) != null; ) {
            if (f.contains("\"content\":\"도배")) got++;
        }
        assertTrue(got > 5 && got < 100, "받은 수: " + got);
        assertTrue(flood.socket.isOpen(), "연결은 끊지 않는다");
    }

    /** 게임 코드에서 예외가 나도 방이 멈추지 않는다 */
    @Test
    void 타이머에서_오류가_나면_그_판만_끝난다() {
        Room broken = new Room(99, "방", GameType.TICTACTOE) {
            @Override
            void timeOut() {
                throw new IllegalStateException("일부러 낸 오류");
            }
        };
        broken.enter("a", "철수", false);
        broken.enter("b", "영희", false);
        broken.setReady("b", true);
        broken.start("a");
        assertTrue(broken.deadline() > 0);
        rooms.timeOut(broken, broken.deadline());
        assertFalse(broken.playing());
        assertEquals(0, broken.deadline());
        assertNotNull(broken.chat.list().stream().filter(m -> m.content().contains("오류")).findFirst().orElse(null));
    }

    @Test
    void 관전_중인_방장이_시작하지_않으면_준비한_사람이_방장이_된다() {
        Room idle = new Room(98, "방", GameType.OMOK);
        idle.enter("h", "방장", true);
        idle.enter("a", "철수", false);
        idle.enter("b", "영희", false);
        idle.setReady("a", true);
        idle.settle();
        long by = idle.hostBy();
        rooms.hostTimeOut(idle, by - 1);
        assertEquals("h", idle.host(), "그사이 다시 재기 시작했으면 옛 타이머는 무시");
        rooms.hostTimeOut(idle, by);
        assertEquals("a", idle.host());
        assertTrue(idle.chat.list().getLast().content().contains("철수님이 방장이 되었습니다"));
    }
}
