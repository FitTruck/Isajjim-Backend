package kr.co.isajjim.global.config.websocket;

import kr.co.isajjim.domains.chat.persistence.repository.ChatRoomRepository;
import kr.co.isajjim.global.security.auth.CustomUserDetails;
import lombok.RequiredArgsConstructor;
import org.springframework.messaging.simp.SimpMessageHeaderAccessor;
import org.springframework.security.authorization.AuthorizationDecision;
import org.springframework.security.authorization.AuthorizationManager;
import org.springframework.security.core.Authentication;
import org.springframework.security.messaging.access.intercept.MessageAuthorizationContext;

import java.util.function.Supplier;
import java.util.regex.Pattern;

@RequiredArgsConstructor
final class ChatSubscriptionAuthorization implements AuthorizationManager<MessageAuthorizationContext<?>> {

    private static final Pattern ROOM = Pattern.compile("/sub/chat/rooms/([1-9][0-9]{0,18})");
    private final ChatRoomRepository rooms;

    @Override
    public AuthorizationDecision authorize(Supplier<? extends Authentication> authentication,
                                           MessageAuthorizationContext<?> context) {
        Authentication auth = authentication.get();
        String destination = SimpMessageHeaderAccessor.getDestination(context.getMessage().getHeaders());
        return new AuthorizationDecision(auth != null && auth.isAuthenticated()
                && auth.getPrincipal() instanceof CustomUserDetails user
                && destination != null && allowed(user.userId(), destination));
    }

    private boolean allowed(Long userId, String destination) {
        if (destination.equals("/sub/user/" + userId)) {
            return true;
        }
        var match = ROOM.matcher(destination);
        if (!match.matches()) {
            return false;
        }
        try {
            return rooms.existsParticipant(Long.valueOf(match.group(1)), userId);
        } catch (NumberFormatException invalidId) {
            return false;
        }
    }
}
