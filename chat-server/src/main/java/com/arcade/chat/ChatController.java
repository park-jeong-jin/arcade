package com.arcade.chat;

import com.arcade.chat.ChatMessage.MessageType;
import com.arcade.room.RoomController;

import java.util.List;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.messaging.handler.annotation.MessageMapping;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.messaging.handler.annotation.SendTo;
import org.springframework.messaging.simp.SimpMessageHeaderAccessor;
import org.springframework.messaging.simp.SimpMessageSendingOperations;
import org.springframework.messaging.simp.annotation.SendToUser;
import org.springframework.messaging.simp.annotation.SubscribeMapping;
import org.springframework.stereotype.Controller;

@Controller
public class ChatController {

    private static final Logger log = LoggerFactory.getLogger(ChatController.class);

    /** sender는 희망 닉네임, page와 browser는 다시 연결했을 때 쓰던 닉네임을 이어받는 비밀 값(Nicknames.join). 모두 없어도 된다 */
    public record JoinRequest(String sender, String page, String browser) {}

    private final Nicknames nicknames;
    private final SimpMessageSendingOperations messagingTemplate;
    private final RoomController rooms;
    private final ChatLog recent = new ChatLog();

    public ChatController(Nicknames nicknames, SimpMessageSendingOperations messagingTemplate,
                          RoomController rooms) {
        this.nicknames = nicknames;
        this.messagingTemplate = messagingTemplate;
        this.rooms = rooms;
    }

    /** 일반 메시지: /app/chat.send 로 받아서 /topic/public 으로 전체 전송. 보낸 사람은 세션의 닉네임만 믿는다 */
    @MessageMapping("/chat.send")
    @SendTo("/topic/public")
    public ChatMessage send(@Payload ChatMessage message, SimpMessageHeaderAccessor accessor) {
        ChatMessage chat = ChatMessage.of(MessageType.CHAT, Nicknames.current(accessor), ChatMessage.content(message.content()));
        recent.add(chat);
        return chat;
    }

    // join/rename/leave는 한 세션에서 동시에 처리될 수 있어(변경 직후 창 닫기 등) synchronized로 닉네임이 새지 않게 한다

    /** 지난 전체 채팅. 클라이언트가 이 경로를 구독하면 한 번 보내 준다 */
    @SubscribeMapping("/chat.history")
    public List<ChatMessage> history() {
        return recent.list();
    }

    /** 입장. 배정된 닉네임은 응답의 sender로 알려준다 */
    @MessageMapping("/chat.join")
    @SendTo("/topic/public")
    @SendToUser(destinations = "/queue/joined", broadcast = false)
    public synchronized ChatMessage join(@Payload JoinRequest request, SimpMessageHeaderAccessor accessor) {
        Map<String, Object> attrs = accessor.getSessionAttributes();
        if (attrs.containsKey("closed")) {
            throw new IllegalArgumentException("이미 끊긴 연결입니다."); // 끊김 처리가 입장보다 먼저 돌았다
        }
        if (attrs.containsKey("username")) {
            throw new IllegalArgumentException("이미 입장했습니다.");
        }
        String name = nicknames.join(request.sender(), accessor.getSessionId(), request.page(), request.browser());
        attrs.put("username", name);
        log.info("입장: {} (session={})", name, accessor.getSessionId());
        broadcastUsers();
        rooms.broadcastRooms(); // 새로 온 사람이 방 목록을 받도록
        return ChatMessage.of(MessageType.JOIN, name, name + "님이 입장했습니다.");
    }

    /** 닉네임 변경: sender는 새 닉네임. 본인에게는 /queue/renamed 로도 알려준다 */
    @MessageMapping("/chat.rename")
    @SendTo("/topic/public")
    @SendToUser(destinations = "/queue/renamed", broadcast = false)
    public synchronized ChatMessage rename(@Payload ChatMessage message, SimpMessageHeaderAccessor accessor) {
        String before = Nicknames.current(accessor);
        String after = nicknames.change(before, message.sender());
        accessor.getSessionAttributes().put("username", after);
        log.info("닉네임 변경: {} -> {}", before, after);
        broadcastUsers();
        rooms.rename(accessor.getSessionId(), after);
        return ChatMessage.of(MessageType.RENAME, after, before + "님이 " + after + "(으)로 변경했습니다.");
    }

    /** 퇴장: 연결이 끊기면 WebSocketEventListener가 호출한다. closed는 사용자가 탭을 닫았거나 새로고침한 것 */
    public synchronized void leave(SimpMessageHeaderAccessor accessor, boolean closed) {
        Map<String, Object> attrs = accessor.getSessionAttributes();
        if (attrs == null) {
            return;
        }
        attrs.put("closed", true); // 아직 처리되지 않은 입장 요청이 있어도 거절되게
        String username = (String) attrs.remove("username");
        if (username == null) {
            return; // 입장한 적 없거나 이미 퇴장 처리됨
        }
        // 방에 있으면 자리를 비워두는 동안 닉네임도 잡아두고, 방이 정리할 때 푼다
        String session = accessor.getSessionId();
        boolean held = rooms.disconnect(session, closed);
        if (!session.equals(nicknames.sessionOf(username))) {
            return; // 끊긴 줄 모르는 사이 다시 연결해 닉네임을 이어받았다. 나간 게 아니다
        }
        if (held) {
            nicknames.hold(username);
        } else {
            nicknames.release(username, session);
        }
        log.info("퇴장: {}", username);
        broadcastUsers();
        messagingTemplate.convertAndSend("/topic/public",
                ChatMessage.of(MessageType.LEAVE, username, username + "님이 퇴장했습니다."));
    }

    /** 접속자가 바뀔 때마다 전체 목록을 보낸다 */
    private void broadcastUsers() {
        messagingTemplate.convertAndSend("/topic/users", nicknames.list());
    }
}
