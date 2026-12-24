package com.arcade.chat;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.event.EventListener;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.messaging.SessionConnectedEvent;
import org.springframework.web.socket.messaging.SessionDisconnectEvent;

/** 연결/끊김 이벤트 처리. 브라우저를 닫아도 퇴장 메시지가 나가게 합니다. */
@Component
public class WebSocketEventListener {

    private static final Logger log = LoggerFactory.getLogger(WebSocketEventListener.class);
    private final ChatController chatController;

    public WebSocketEventListener(ChatController chatController) {
        this.chatController = chatController;
    }

    @EventListener
    public void onConnect(SessionConnectedEvent event) {
        log.info("소켓 연결됨 (session={})", StompHeaderAccessor.wrap(event.getMessage()).getSessionId());
    }

    @EventListener
    public void onDisconnect(SessionDisconnectEvent event) {
        // 탭이나 브라우저를 닫거나 새로고침하면 브라우저가 1001을 보낸다. 강제 종료나 네트워크 끊김은 다른 코드다
        boolean closed = event.getCloseStatus().equalsCode(CloseStatus.GOING_AWAY);
        chatController.leave(StompHeaderAccessor.wrap(event.getMessage()), closed);
    }
}
