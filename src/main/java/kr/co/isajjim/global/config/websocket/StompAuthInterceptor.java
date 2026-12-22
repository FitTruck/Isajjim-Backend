package kr.co.isajjim.global.config.websocket;

import kr.co.isajjim.global.common.Constants;
import kr.co.isajjim.global.security.auth.CustomUserDetails;
import kr.co.isajjim.global.security.token.JwtProvider;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.MessageDeliveryException;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.messaging.support.MessageHeaderAccessor;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Component;

import java.util.HashSet;
import java.util.Set;

@Component
@RequiredArgsConstructor
public class StompAuthInterceptor implements ChannelInterceptor {

    static final String SESSION_USER = StompAuthInterceptor.class.getName() + ".user";
    private static final String SUBSCRIPTIONS = StompAuthInterceptor.class.getName() + ".subscriptions";
    private static final int MAX_SUBSCRIPTIONS = 64;
    private final JwtProvider jwtProvider;

    @Override
    public Message<?> preSend(Message<?> message, MessageChannel channel) {
        // Spring의 userChangeCallback을 보존해야 이후 프레임에도 같은 사용자가 전달된다.
        var headers = MessageHeaderAccessor.getAccessor(message, StompHeaderAccessor.class);
        if (headers == null) {
            return message;
        }
        StompCommand command = headers.getCommand();
        if (command == StompCommand.CONNECT || command == StompCommand.STOMP) {
            var values = headers.getNativeHeader(HttpHeaders.AUTHORIZATION);
            String value = values != null && values.size() == 1 ? values.get(0) : null;
            headers.removeNativeHeader(HttpHeaders.AUTHORIZATION);
            var attributes = headers.getSessionAttributes();
            if (value == null || !value.startsWith(Constants.BEARER) || attributes == null
                    || attributes.containsKey(SESSION_USER)) {
                throw unauthorized();
            }
            Authentication auth;
            try {
                auth = jwtProvider.getAuthentication(value.substring(Constants.BEARER.length()));
            } catch (RuntimeException invalid) {
                throw unauthorized();
            }
            if (!(auth.getPrincipal() instanceof CustomUserDetails user) || !user.hasActiveRole()) {
                throw unauthorized();
            }
            headers.setUser(auth);
            attributes.put(SESSION_USER, user);
            attributes.put(SUBSCRIPTIONS, new Subscriptions());
        } else if (command == StompCommand.SUBSCRIBE || command == StompCommand.SEND) {
            if (!(headers.getUser() instanceof Authentication auth)
                    || !(auth.getPrincipal() instanceof CustomUserDetails user)
                    || !jwtProvider.isActive(user)) {
                throw unauthorized();
            }
        }
        if (command == StompCommand.SUBSCRIBE || command == StompCommand.UNSUBSCRIBE) {
            var attributes = headers.getSessionAttributes();
            if (attributes == null || !(attributes.get(SUBSCRIPTIONS) instanceof Subscriptions subscriptions)) {
                throw unauthorized();
            }
            subscriptions.update(headers.getSubscriptionId(), command);
        }
        return message;
    }

    private static final class Subscriptions {
        private final Set<String> ids = new HashSet<>();

        synchronized void update(String id, StompCommand command) {
            if (id == null || id.isBlank() || id.length() > 128) {
                throw new MessageDeliveryException("Invalid subscription id");
            }
            if (command == StompCommand.UNSUBSCRIBE) {
                ids.remove(id);
            } else if (ids.size() >= MAX_SUBSCRIPTIONS || !ids.add(id)) {
                throw new MessageDeliveryException("Invalid subscription");
            }
        }
    }

    private MessageDeliveryException unauthorized() {
        return new MessageDeliveryException("401 Unauthorized");
    }
}
