package com.arcade.config;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Lazy;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.MessagingException;
import org.springframework.messaging.simp.config.ChannelRegistration;
import org.springframework.messaging.simp.config.MessageBrokerRegistry;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.scheduling.TaskScheduler;
import org.springframework.web.socket.config.annotation.EnableWebSocketMessageBroker;
import org.springframework.web.socket.config.annotation.StompEndpointRegistry;
import org.springframework.web.socket.config.annotation.WebSocketMessageBrokerConfigurer;

import java.util.Set;

/**
 * 흐름
 *  클라이언트 --(ws://localhost:8080/ws)--> 연결
 *  클라이언트 --SEND /app/chat.send-----> ChatController
 *  ChatController --/topic/public-------> 구독 중인 모든 클라이언트
 */
@Configuration
@EnableWebSocketMessageBroker
public class WebSocketConfig implements WebSocketMessageBrokerConfigurer {

    /** 클라이언트가 구독할 수 있는 경로. 와일드카드나 남의 /queue/...-user<세션> 구독을 막는다 */
    private static final Set<String> SUBSCRIBABLE = Set.of(
            "/topic/public", "/topic/users", "/topic/rooms",
            "/user/queue/errors", "/user/queue/joined", "/user/queue/renamed", "/app/chat.history",
            "/user/queue/room", "/user/queue/room-chat", "/user/queue/room-history", "/user/queue/room-draw", "/user/queue/room-pointer", "/user/queue/invite");

    private final TaskScheduler heartbeatScheduler;

    // 이 설정 클래스가 만들어진 뒤에 Spring이 등록하는 빈이라 @Lazy로 받는다
    public WebSocketConfig(@Lazy @Qualifier("messageBrokerTaskScheduler") TaskScheduler heartbeatScheduler) {
        this.heartbeatScheduler = heartbeatScheduler;
    }

    @Override
    public void registerStompEndpoints(StompEndpointRegistry registry) {
        // 한 클라이언트가 보낸 순서대로 처리 (접속자 목록 구독 -> 입장 순서가 뒤집히면 목록을 놓친다)
        registry.setPreserveReceiveOrder(true);
        registry.addEndpoint("/ws")
                // 개발용: React 개발 서버(5173) 허용. 배포하면 화면과 주소가 같아서 따로 넣지 않아도 된다
                .setAllowedOriginPatterns("http://localhost:*");
    }

    @Override
    public void configureMessageBroker(MessageBrokerRegistry registry) {
        // 보낸 순서대로 도착하게 한다 (예전 접속자 목록이 최신 목록을 덮어쓰지 않도록)
        registry.setPreservePublishOrder(true);
        // 서버 -> 클라이언트 브로드캐스트 경로
        // 하트비트 {서버가 보내는 간격, 클라이언트가 보내야 하는 간격}(ms).
        // 클라이언트 신호가 간격의 3배(30초) 동안 없으면 연결을 정리하고 퇴장 처리한다
        registry.enableSimpleBroker("/topic", "/queue")
                .setTaskScheduler(heartbeatScheduler)
                .setHeartbeatValue(new long[] {10_000, 10_000});
        // 클라이언트 -> 서버(@MessageMapping) 경로 접두사
        registry.setApplicationDestinationPrefixes("/app");
    }

    /** 클라이언트는 /app/ 으로만 보내고(브로커로 직접 보내 남을 사칭하지 못하게), 정해진 경로만 구독한다 */
    @Override
    public void configureClientInboundChannel(ChannelRegistration registration) {
        registration.interceptors(new ChannelInterceptor() {
            @Override
            public Message<?> preSend(Message<?> message, MessageChannel channel) {
                StompHeaderAccessor accessor = StompHeaderAccessor.wrap(message);
                String destination = accessor.getDestination();
                StompCommand command = accessor.getCommand();
                if (command == StompCommand.SUBSCRIBE && !SUBSCRIBABLE.contains(destination)
                        || command == StompCommand.SEND && (destination == null || !destination.startsWith("/app/"))) {
                    throw new MessagingException("허용되지 않는 경로입니다: " + destination);
                }
                return message;
            }
        });
    }
}
