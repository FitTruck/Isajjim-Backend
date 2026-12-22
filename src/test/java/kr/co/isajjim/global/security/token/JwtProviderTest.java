package kr.co.isajjim.global.security.token;

import kr.co.isajjim.domains.refreshtoken.domain.service.RefreshTokenService;
import kr.co.isajjim.domains.user.domain.constant.Role;
import kr.co.isajjim.global.common.ResponseCode;
import kr.co.isajjim.global.config.properties.JwtProperties;
import kr.co.isajjim.global.exception.BaseException;
import kr.co.isajjim.global.security.auth.CustomUserDetails;
import kr.co.isajjim.global.security.auth.CustomUserDetailsService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UsernameNotFoundException;

import java.util.List;

import org.assertj.core.api.ThrowableAssert;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class JwtProviderTest {
    private final CustomUserDetailsService users = mock(CustomUserDetailsService.class);
    private final RefreshTokenService sessions = mock(RefreshTokenService.class);
    private final JwtProvider provider = new JwtProvider(new JwtProperties("s".repeat(32),
            new JwtProperties.AccessTokenProperties(60_000),
            new JwtProperties.RefreshTokenProperties(86_400_000, 1)), users, sessions);

    @DisplayName("토큰 종류가 다르거나 잘못된 토큰은 저장소를 조회하기 전에 거부한다.")
    @Test
    void rejectsTokenConfusionAndInvalidTokensBeforeStorageAccess() {
        Token pair = provider.issueToken(7L, Role.USER);
        clearInvocations(sessions);
        assertInvalid(() -> provider.getAuthentication(pair.refreshToken()));
        assertInvalid(() -> provider.reissueTokens(pair.accessToken()));
        assertInvalid(() -> provider.reissueTokens("invalid"));
        assertInvalid(() -> provider.getAuthentication(""));
        assertInvalid(() -> provider.getAuthentication(".".repeat(8193)));
        verifyNoInteractions(users, sessions);
    }

    @DisplayName("로그아웃된 세션이나 탈퇴한 계정의 토큰은 거부한다.")
    @Test
    void rejectsRevokedAndDeletedAccounts() {
        Token pair = provider.issueToken(7L, Role.USER);
        assertInvalid(() -> provider.getAuthentication(pair.accessToken()));
        verifyNoInteractions(users);
        when(sessions.isActive(eq(7L), anyString())).thenReturn(true);
        when(users.loadUserByUsername("7")).thenThrow(new UsernameNotFoundException("removed"));
        assertInvalid(() -> provider.getAuthentication(pair.accessToken()));
        assertInvalid(() -> provider.reissueTokens(pair.refreshToken()));
    }

    @DisplayName("로그인과 토큰 재발급마다 새 토큰을 발급하고, 현재 권한을 반영한다.")
    @Test
    void loginAndRotationAreUniqueAndUseCurrentPermissions() {
        Token pair = provider.issueToken(7L, Role.ADMIN);
        assertThat(provider.issueToken(7L, Role.ADMIN).refreshToken()).isNotEqualTo(pair.refreshToken());
        when(users.loadUserByUsername("7")).thenReturn(new CustomUserDetails(7L, Role.USER,
                List.of(new SimpleGrantedAuthority("ROLE_USER"))));
        when(sessions.rotate(eq(7L), anyString(), anyString(), any())).thenReturn(true, false);
        when(sessions.isActive(eq(7L), anyString())).thenReturn(true);

        var rotated = provider.reissueTokens(pair.refreshToken());
        assertThat(rotated.refreshToken()).isNotBlank().isNotEqualTo(pair.refreshToken());
        assertThat(rotated.accessToken()).isNotEqualTo(pair.accessToken());
        var auth = provider.getAuthentication(rotated.accessToken());
        assertThat(auth.getName()).isEqualTo("7");
        assertThat(auth.getAuthorities()).extracting("authority").containsExactly("ROLE_USER");
        assertInvalid(() -> provider.reissueTokens(pair.refreshToken()));
    }

    private void assertInvalid(ThrowableAssert.ThrowingCallable action) {
        assertThatThrownBy(action).isInstanceOfSatisfying(BaseException.class,
                e -> assertThat(e.getResponseCode()).isEqualTo(ResponseCode.INVALID_JWT_TOKEN));
    }
}
