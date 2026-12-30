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

import java.util.EnumSet;
import java.util.Map;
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

    /** 클라이언트가 보낼 수 있는 명령. MESSAGE를 받으면 브로커가 그대로 배달해 남을 사칭할 수 있으니, 쓰는 것만 받는다 */
    private static final Set<StompCommand> COMMANDS = EnumSet.of(StompCommand.CONNECT, StompCommand.STOMP, StompCommand.DISCONNECT,
            StompCommand.SUBSCRIBE, StompCommand.UNSUBSCRIBE, StompCommand.SEND);

    /** 도배 막기: 연결마다 초당 RATE만큼 차는 BURST짜리 통에서 요청마다 덜어 쓴다. 채팅처럼 드문 요청은 10, 포인터·그림·수(손으로는 초당 40번쯤)는 1 */
    private static final double RATE = 60, BURST = 200;
    private static final Set<String> FREQUENT = Set.of("/app/room.pointer", "/app/room.draw", "/app/room.move", "/app/room.jar", "/app/room.shoot");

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
                // 하트비트는 명령이 없고, 끊는 것(DISCONNECT)은 정리해야 하니 버리지 않는다
                if (command != null && command != StompCommand.DISCONNECT
                        && flooding(accessor.getSessionAttributes(), command == StompCommand.SEND && destination != null && !FREQUENT.contains(destination) ? 10 : 1)) {
                    return null; // 버린다
                }
                if (command != null && !COMMANDS.contains(command)
                        || command == StompCommand.SUBSCRIBE && !SUBSCRIBABLE.contains(destination)
                        || command == StompCommand.SEND && (destination == null || !destination.startsWith("/app/"))) {
                    throw new MessagingException("허용되지 않는 요청입니다: " + command + " " + destination);
                }
                return message;
            }
        });
    }

    /** 이 연결이 너무 많이 보내고 있는지. 한 연결의 요청은 순서대로 오지만, 만약을 위해 잠근다 */
    private static boolean flooding(Map<String, Object> attrs, int cost) {
        if (attrs == null) return false;
        double[] bucket = (double[]) attrs.computeIfAbsent("rate", k -> new double[] {BURST, System.nanoTime()}); // {남은 양, 마지막 시각}
        synchronized (bucket) {
            long now = System.nanoTime();
            bucket[0] = Math.min(BURST, bucket[0] + (now - bucket[1]) / 1e9 * RATE);
            bucket[1] = now;
            if (bucket[0] < cost) return true;
            bucket[0] -= cost;
            return false;
        }
    }
}
