package kr.co.isajjim.global.security.usecase;

import kr.co.isajjim.domains.user.domain.constant.Role;
import kr.co.isajjim.domains.user.domain.constant.UserStatus;
import kr.co.isajjim.domains.user.domain.service.UserService;
import kr.co.isajjim.domains.user.persistence.entity.UserEntity;
import kr.co.isajjim.global.common.ResponseCode;
import kr.co.isajjim.global.security.client.apple.AppleAuthClient;
import kr.co.isajjim.global.security.client.google.GoogleAuthClient;
import kr.co.isajjim.global.security.client.naver.NaverAuthClient;
import kr.co.isajjim.global.security.component.OAuthOidcHelper;
import kr.co.isajjim.global.security.constant.SocialProvider;
import kr.co.isajjim.global.security.dto.AppleTokenResponse;
import kr.co.isajjim.global.security.dto.OidcPayload;
import kr.co.isajjim.global.security.dto.SignUpRequest;
import kr.co.isajjim.global.security.properties.google.GoogleOidcProperties;
import kr.co.isajjim.global.security.token.JwtProvider;
import kr.co.isajjim.global.security.token.Token;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class AppleSignUpTest {

    private final OAuthOidcHelper oidc = mock(OAuthOidcHelper.class);
    private final UserService users = mock(UserService.class);
    private final JwtProvider jwt = mock(JwtProvider.class);
    private final AppleAuthClient apple = mock(AppleAuthClient.class);
    private final OAuth2UseCase useCase = new OAuth2UseCase(oidc, users, jwt, mock(GoogleAuthClient.class),
            mock(GoogleOidcProperties.class), mock(NaverAuthClient.class), apple);

    @BeforeEach
    void setUp() {
        when(oidc.getPayload(SocialProvider.APPLE, "id"))
                .thenReturn(new OidcPayload("iss", "com.isajjim", "sub", null, "User"));
        when(jwt.issueToken(any(), any())).thenReturn(mock(Token.class));
        when(apple.isConfigured()).thenReturn(true);
    }

    @DisplayName("약관에 동의하기 전이면 앱이 알려 준 이름만 저장하고, 한 번만 쓸 수 있는 인증 코드는 아껴 둔다.")
    @Test
    void keepsNameButDoesNotSpendCodeBeforeAgreement() {
        givenUser("홍길동", UserStatus.PENDING);
        assertThatThrownBy(() -> useCase.signUp(SocialProvider.APPLE, request(false, " 홍길동 ")))
                .extracting("responseCode").isEqualTo(ResponseCode.NEED_REGISTER);
        verify(apple, never()).getToken(any(), any());
    }

    @DisplayName("로그인에 성공하면 탈퇴 때 쓸 토큰을 앱의 번들 ID와 함께 저장한다.")
    @Test
    void savesRefreshTokenWithBundleId() {
        givenUser("User", UserStatus.ACTIVE);
        when(apple.getToken("com.isajjim", "code")).thenReturn(new AppleTokenResponse("refresh", "id"));
        useCase.signUp(SocialProvider.APPLE, request(true, null));
        verify(users).updateSocialRefreshToken(1L, "com.isajjim:refresh");
    }

    @DisplayName("다른 사람의 인증 코드이거나 Apple 서버가 응답하지 않으면, 토큰은 저장하지 않지만 로그인은 된다.")
    @Test
    void signsInWithoutSavingUntrustedToken() {
        givenUser("User", UserStatus.ACTIVE);
        when(oidc.getPayload(SocialProvider.APPLE, "other"))
                .thenReturn(new OidcPayload("iss", "com.isajjim", "other-sub", null, "User"));
        when(apple.getToken("com.isajjim", "code")).thenReturn(new AppleTokenResponse("refresh", "other"))
                .thenThrow(new IllegalStateException());
        assertThat(useCase.signUp(SocialProvider.APPLE, request(true, null))).isNotNull();
        assertThat(useCase.signUp(SocialProvider.APPLE, request(true, null))).isNotNull();
        verify(users, never()).updateSocialRefreshToken(any(), any());
    }

    private SignUpRequest.Oidc request(boolean agreed, String name) {
        return new SignUpRequest.Oidc("id", agreed, "code", name);
    }

    private void givenUser(String expectedName, UserStatus status) {
        UserEntity user = mock(UserEntity.class);
        when(user.getId()).thenReturn(1L);
        when(user.getRole()).thenReturn(Role.USER);
        when(user.getStatus()).thenReturn(status);
        when(users.getOrSaveUser(eq(expectedName), eq(SocialProvider.APPLE), eq("sub"), isNull(), any())).thenReturn(user);
    }
}
