package kr.co.isajjim.global.security.usecase;

import kr.co.isajjim.domains.user.domain.constant.UserStatus;
import kr.co.isajjim.domains.user.domain.service.UserService;
import kr.co.isajjim.domains.user.persistence.entity.UserEntity;
import kr.co.isajjim.global.annotation.UseCase;
import kr.co.isajjim.global.common.ResponseCode;
import kr.co.isajjim.global.exception.BaseException;
import kr.co.isajjim.global.security.auth.CustomUserDetails;
import kr.co.isajjim.global.security.client.google.GoogleAuthClient;
import kr.co.isajjim.global.security.client.naver.NaverAuthClient;
import kr.co.isajjim.global.security.component.OAuthOidcHelper;
import kr.co.isajjim.global.security.constant.SocialProvider;
import kr.co.isajjim.global.security.dto.GoogleTokenResponse;
import kr.co.isajjim.global.security.dto.NaverUserInfoResponse;
import kr.co.isajjim.global.security.dto.OidcPayload;
import kr.co.isajjim.global.security.dto.SignUpRequest;
import kr.co.isajjim.global.security.properties.google.GoogleOidcProperties;
import kr.co.isajjim.global.security.token.JwtProvider;
import kr.co.isajjim.global.security.token.Token;
import kr.co.isajjim.global.security.token.TokenResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

@Slf4j
@UseCase
@RequiredArgsConstructor
public class OAuth2UseCase {

    private final OAuthOidcHelper oauthOidcHelper;
    private final UserService userService;
    private final JwtProvider jwtProvider;
    private final GoogleAuthClient googleAuthClient;
    private final GoogleOidcProperties googleOidcProperties;
    private final NaverAuthClient naverAuthClient;

    public TokenResponse signUp(SocialProvider provider, SignUpRequest.Oidc request) {
        String socialId;
        String email;
        String name;

        if (provider == SocialProvider.NAVER) {
            NaverUserInfoResponse userInfo = naverAuthClient.getUserInfo(request.idToken());
            if (userInfo == null || userInfo.response() == null || !StringUtils.hasText(userInfo.response().id())) {
                throw new BaseException(ResponseCode.INVALID_JWT_TOKEN);
            }
            NaverUserInfoResponse.Response naverResponse = userInfo.response();
            socialId = naverResponse.id();
            email = naverResponse.email();
            name = naverResponse.name();
        } else {
            OidcPayload payload = oauthOidcHelper.getPayload(provider, request.idToken());
            socialId = payload.sub();
            email = payload.email();
            name = payload.name();
        }

        UserStatus initialStatus = request.termsAgreed() ? UserStatus.ACTIVE : UserStatus.PENDING;
        UserEntity user = userService.getOrSaveUser(name, provider, socialId, email, initialStatus);

        if (user.getStatus() == UserStatus.PENDING) {
            if (request.termsAgreed()) {
                userService.completeSignup(user.getId());
            } else {
                throw new BaseException(ResponseCode.NEED_REGISTER);
            }
        }

        if (provider == SocialProvider.GOOGLE && StringUtils.hasText(request.authCode())) {
            saveGoogleRefreshToken(user.getId(), socialId, request.authCode());
        }

        Token token = jwtProvider.issueToken(user.getId(), user.getRole());

        return TokenResponse.builder()
                .userId(user.getId())
                .accessToken(token.accessToken())
                .refreshToken(token.refreshToken())
                .build();
    }

    private void saveGoogleRefreshToken(Long userId, String socialId, String code) {
        try {
            GoogleTokenResponse response = googleAuthClient.getToken(googleOidcProperties.getSecret(),
                    googleOidcProperties.getClientSecret(), code, "authorization_code", "");
            if (response != null && StringUtils.hasText(response.refreshToken()) && StringUtils.hasText(response.idToken())
                    && socialId.equals(oauthOidcHelper.getPayload(SocialProvider.GOOGLE, response.idToken()).sub())) {
                userService.updateSocialRefreshToken(userId, response.refreshToken());
            }
        } catch (RuntimeException ex) {
            log.warn("소셜 인증 코드 교환 실패. error={}", ex.getClass().getSimpleName());
        }
    }

    @Transactional
    public void agreeTerms(Long userId) {
        userService.completeSignup(userId);
    }

    public void logOut(CustomUserDetails user) {
        jwtProvider.revoke(user);
    }
}
