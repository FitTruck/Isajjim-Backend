package kr.co.isajjim.global.config.websocket;

import kr.co.isajjim.global.security.auth.CustomUserDetails;
import kr.co.isajjim.global.security.properties.OAuth2RedirectProperties;
import kr.co.isajjim.global.security.token.JwtProvider;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.messaging.simp.config.ChannelRegistration;
import org.springframework.messaging.simp.config.MessageBrokerRegistry;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.WebSocketMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.config.annotation.*;
import org.springframework.web.socket.handler.WebSocketHandlerDecorator;
import org.springframework.web.socket.handler.WebSocketSessionDecorator;

import java.io.IOException;

@Configuration
@EnableWebSocketMessageBroker
@RequiredArgsConstructor
@Order(Ordered.HIGHEST_PRECEDENCE + 99)
public class WebSocketConfig implements WebSocketMessageBrokerConfigurer {

    private final StompAuthInterceptor stompAuthInterceptor;
    private final OAuth2RedirectProperties redirects;
    private final JwtProvider jwtProvider;

    @Override
    public void configureMessageBroker(MessageBrokerRegistry registry) {
        registry.enableSimpleBroker("/sub");
        registry.setApplicationDestinationPrefixes("/pub");
    }

    @Override
    public void registerStompEndpoints(StompEndpointRegistry registry) {
        registry.addEndpoint("/ws/chat").setAllowedOrigins(redirects.webOrigins().toArray(String[]::new));
    }

    @Override
    public void configureClientInboundChannel(ChannelRegistration registration) {
        registration.interceptors(stompAuthInterceptor);
        registration.taskExecutor().corePoolSize(2).maxPoolSize(8).queueCapacity(256);
    }

    @Override
    public void configureClientOutboundChannel(ChannelRegistration registration) {
        registration.taskExecutor().corePoolSize(2).maxPoolSize(8).queueCapacity(512);
    }

    @Override
    public void configureWebSocketTransport(WebSocketTransportRegistration transport) {
        transport.setMessageSizeLimit(16 * 1024).setSendBufferSizeLimit(256 * 1024)
                .setSendTimeLimit(10_000).setTimeToFirstMessage(10_000);
        // 구독만 유지한 채로 토큰이 만료되거나 로그아웃된 연결에도 새 메시지를 보내지 않는다.
        transport.addDecoratorFactory(handler -> new WebSocketHandlerDecorator(handler) {
            @Override
            public void afterConnectionEstablished(WebSocketSession session) throws Exception {
                super.afterConnectionEstablished(new WebSocketSessionDecorator(session) {
                    @Override
                    public void sendMessage(WebSocketMessage<?> message) throws IOException {
                        Object principal = getAttributes().get(StompAuthInterceptor.SESSION_USER);
                        if (principal instanceof CustomUserDetails user && !jwtProvider.isActive(user)) {
                            close(CloseStatus.POLICY_VIOLATION.withReason("401 Unauthorized"));
                            return;
                        }
                        super.sendMessage(message);
                    }
                });
            }
        });
    }
}
