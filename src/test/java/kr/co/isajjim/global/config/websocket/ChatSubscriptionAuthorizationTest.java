package kr.co.isajjim.global.config.websocket;

import kr.co.isajjim.domains.chat.persistence.repository.ChatRoomRepository;
import kr.co.isajjim.domains.user.domain.constant.Role;
import kr.co.isajjim.global.security.auth.CustomUserDetails;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.messaging.simp.SimpMessageHeaderAccessor;
import org.springframework.messaging.simp.SimpMessageType;
import org.springframework.messaging.support.MessageBuilder;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.messaging.access.intercept.MessageAuthorizationContext;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

class ChatSubscriptionAuthorizationTest {
    private final ChatRoomRepository rooms = mock(ChatRoomRepository.class);
    private final ChatSubscriptionAuthorization access = new ChatSubscriptionAuthorization(rooms);

    @DisplayName("사용자는 자신의 알림과 참여한 채팅방만 구독할 수 있다.")
    @Test
    void subscribesOnlyToOwnNotificationsAndJoinedRooms() {
        assertThat(allowed("/sub/user/21")).isTrue();
        assertThat(allowed("/sub/user/210")).isFalse();
        verifyNoInteractions(rooms);
        when(rooms.existsParticipant(7L, 21L)).thenReturn(true);
        assertThat(allowed("/sub/chat/rooms/7")).isTrue();
        assertThat(allowed("/sub/chat/rooms/8")).isFalse();
    }

    @DisplayName("형식이 잘못되었거나 패턴이 들어간 구독 경로는 DB 조회 없이 거부된다.")
    @ParameterizedTest
    @ValueSource(strings = {"/sub/**", "/sub/user/*", "/sub/chat/rooms/*", "/sub/chat/rooms/7/extra",
            "/sub/chat/rooms/0", "/sub/chat/rooms/9223372036854775808", "/sub/chat/rooms/-1",
            "/pub/chat/rooms/7/messages", "/sub/user/021", "/sub/user/21/"})
    void malformedAndPatternSubscriptionsAreDeniedWithoutQuery(String destination) {
        assertThat(allowed(destination)).isFalse();
        verifyNoInteractions(rooms);
    }

    private boolean allowed(String destination) {
        var user = new CustomUserDetails(21L, Role.USER, List.of(new SimpleGrantedAuthority("ROLE_USER")));
        var auth = UsernamePasswordAuthenticationToken.authenticated(user, null, user.getAuthorities());
        var headers = SimpMessageHeaderAccessor.create(SimpMessageType.SUBSCRIBE);
        headers.setDestination(destination);
        var message = MessageBuilder.createMessage(new byte[0], headers.getMessageHeaders());
        return access.authorize(() -> auth, new MessageAuthorizationContext<>(message)).isGranted();
    }
}
