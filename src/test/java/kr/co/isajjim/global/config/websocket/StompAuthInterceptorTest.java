package kr.co.isajjim.global.config.websocket;

import kr.co.isajjim.domains.user.domain.constant.Role;
import kr.co.isajjim.global.security.auth.CustomUserDetails;
import kr.co.isajjim.global.security.token.JwtProvider;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.MessageDeliveryException;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.MessageBuilder;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

class StompAuthInterceptorTest {

    private final JwtProvider jwt = mock(JwtProvider.class);
    private final StompAuthInterceptor interceptor = new StompAuthInterceptor(jwt);
    private final MessageChannel channel = mock(MessageChannel.class);
    private final Map<String, Object> session = new HashMap<>();

    @DisplayName("인증 헤더가 중복되면 연결을 거부하고, 약관 미동의 사용자는 연결할 수 없다.")
    @Test
    void duplicateCredentialsAreRemovedAndPendingAccountsAreDenied() {
        var connect = connect();
        connect.addNativeHeader(HttpHeaders.AUTHORIZATION, "Bearer duplicate");
        assertThatThrownBy(() -> send(connect)).isInstanceOf(MessageDeliveryException.class);
        assertThat(connect.getNativeHeader(HttpHeaders.AUTHORIZATION)).isNull();
        verifyNoInteractions(jwt);
        var pending = new CustomUserDetails(1L, Role.USER, List.of(new SimpleGrantedAuthority("PENDING_SIGNUP")));
        when(jwt.getAuthentication("access")).thenReturn(
                UsernamePasswordAuthenticationToken.authenticated(pending, null, pending.getAuthorities()));
        assertThatThrownBy(() -> send(connect())).isInstanceOf(MessageDeliveryException.class);
        assertThat(session).isEmpty();
    }

    @DisplayName("연결당 구독 수는 제한되고, 구독을 해제해야 다시 구독할 수 있다.")
    @Test
    void capsLiveSubscriptionsAndFreesAnIdOnlyOnUnsubscribe() {
        var user = new CustomUserDetails(1L, Role.USER, List.of(new SimpleGrantedAuthority(Role.USER.getKey())));
        var auth = UsernamePasswordAuthenticationToken.authenticated(user, null, user.getAuthorities());
        when(jwt.getAuthentication("access")).thenReturn(auth);
        when(jwt.isActive(user)).thenReturn(true);
        var frame = connect();
        send(frame);
        assertThat(frame.getNativeHeader(HttpHeaders.AUTHORIZATION)).isNull();
        assertThat(frame.getUser()).isSameAs(auth);
        assertThatThrownBy(() -> send(connect())).isInstanceOf(MessageDeliveryException.class);

        for (int i = 0; i < 64; i++) {
            subscribe("room-" + i);
        }
        assertThatThrownBy(() -> subscribe("overflow")).isInstanceOf(MessageDeliveryException.class);
        var remove = StompHeaderAccessor.create(StompCommand.UNSUBSCRIBE);
        remove.setSubscriptionId("room-0");
        send(remove);
        assertThatThrownBy(() -> subscribe("room-1")).isInstanceOf(MessageDeliveryException.class);
        assertThatThrownBy(() -> subscribe("x".repeat(129))).isInstanceOf(MessageDeliveryException.class);
        subscribe("room-0");
        when(jwt.isActive(user)).thenReturn(false);
        var message = StompHeaderAccessor.create(StompCommand.SEND);
        message.setUser(auth);
        assertThatThrownBy(() -> send(message)).isInstanceOf(MessageDeliveryException.class);
    }

    private StompHeaderAccessor connect() {
        var frame = StompHeaderAccessor.create(StompCommand.CONNECT);
        frame.setNativeHeader(HttpHeaders.AUTHORIZATION, "Bearer access");
        return frame;
    }

    private void subscribe(String id) {
        var frame = StompHeaderAccessor.create(StompCommand.SUBSCRIBE);
        frame.setUser(jwt.getAuthentication("access"));
        frame.setSubscriptionId(id);
        send(frame);
    }

    private void send(StompHeaderAccessor frame) {
        frame.setSessionAttributes(session);
        frame.setLeaveMutable(true);
        interceptor.preSend(MessageBuilder.createMessage(new byte[0], frame.getMessageHeaders()), channel);
    }
}
