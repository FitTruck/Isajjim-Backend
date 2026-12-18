package kr.co.isajjim.global.config.websocket;

import kr.co.isajjim.domains.chat.persistence.repository.ChatRoomRepository;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.messaging.Message;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.security.authorization.AuthorizationManager;
import org.springframework.security.config.annotation.web.socket.EnableWebSocketSecurity;
import org.springframework.security.messaging.access.intercept.MessageMatcherDelegatingAuthorizationManager;

import static org.springframework.messaging.simp.SimpMessageType.*;

@Configuration
@EnableWebSocketSecurity
public class WebSocketSecurityConfig {

    @Bean
    AuthorizationManager<Message<?>> messageAuthorizationManager(
            MessageMatcherDelegatingAuthorizationManager.Builder messages, ChatRoomRepository rooms) {
        return messages
                .simpTypeMatchers(DISCONNECT, UNSUBSCRIBE, HEARTBEAT).permitAll()
                .simpTypeMatchers(CONNECT).authenticated()
                .simpTypeMatchers(SUBSCRIBE).access(new ChatSubscriptionAuthorization(rooms))
                .simpMessageDestMatchers("/pub/chat/rooms/{roomId}/messages").authenticated()
                .anyMessage().denyAll()
                .build();
    }

    // 쿠키 인증을 사용하지 않는다. CONNECT 프레임의 Bearer 토큰과 허용된 Origin을 검증한다.
    @Bean("csrfChannelInterceptor")
    public ChannelInterceptor csrfChannelInterceptor() {
        return new ChannelInterceptor() {};
    }
}
