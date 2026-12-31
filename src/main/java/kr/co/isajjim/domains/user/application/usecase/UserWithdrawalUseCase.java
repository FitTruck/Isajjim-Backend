package kr.co.isajjim.domains.user.application.usecase;

import kr.co.isajjim.domains.chat.domain.service.DeviceTokenService;
import kr.co.isajjim.domains.notification.domain.service.NotificationService;
import kr.co.isajjim.domains.refreshtoken.domain.service.RefreshTokenService;
import kr.co.isajjim.domains.quote.domain.service.QuoteClosingService;
import kr.co.isajjim.domains.user.domain.service.PartnerProfileService;
import kr.co.isajjim.domains.user.domain.service.UserService;
import kr.co.isajjim.domains.user.persistence.entity.UserEntity;
import kr.co.isajjim.global.annotation.UseCase;
import kr.co.isajjim.global.security.client.apple.AppleAuthClient;
import kr.co.isajjim.global.security.dto.AppleRefreshToken;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestTemplate;

@Slf4j
@UseCase
@RequiredArgsConstructor
public class UserWithdrawalUseCase {

    private final UserService userService;
    private final TransactionTemplate transactions;
    private final RestTemplate restTemplate;
    private final RefreshTokenService refreshTokenService;
    private final DeviceTokenService deviceTokenService;
    private final NotificationService notificationService;
    private final PartnerProfileService partnerProfileService;
    private final QuoteClosingService quoteClosingService;
    private final AppleAuthClient appleAuthClient;

    @Value("${spring.security.oauth2.client.registration.kakao.admin-key:}")
    private String kakaoAdminKey;

    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public void withdraw(Long userId) {
        UserEntity deleted = transactions.execute(status -> {
            UserEntity user = userService.getUserForUpdate(userId);
            // MySQL은 첫 일반 조회 시점의 데이터를 계속 보여주므로, 업체를 잠근 뒤에 예약을 확인한다.
            partnerProfileService.deleteByUserId(userId);
            quoteClosingService.closeForWithdrawal(userId);
            deviceTokenService.unregisterAll(userId);
            notificationService.removeAll(userId);
            userService.deleteUser(user);
            // FK 제약 검사 후 세션을 폐기한다. Redis가 실패하면 삭제도 롤백한다.
            refreshTokenService.deleteAllRefreshToken(userId);
            return user;
        });
        if (deleted == null) {
            throw new IllegalStateException("탈퇴 결과가 없습니다.");
        }

        // 소셜 연결은 삭제 커밋 후에만 해제한다. 원격 API 대기 중에는 DB 연결을 점유하지 않는다.
        switch (deleted.getSocialProvider()) {
            case KAKAO -> unlinkKakao(deleted.getSocialId());
            case GOOGLE -> revokeGoogle(deleted.getSocialRefreshToken());
            case APPLE -> revokeApple(deleted.getSocialRefreshToken());
            case NAVER -> log.debug("네이버 계정 탈퇴 처리 완료");
        }
    }

    private void unlinkKakao(String socialId) {
        if (kakaoAdminKey == null || kakaoAdminKey.isBlank()) {
            log.error("Kakao Admin Key is not configured. Skipping unlink.");
            return;
        }

        String url = "https://kapi.kakao.com/v1/user/unlink";
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_FORM_URLENCODED);
        headers.set("Authorization", "KakaoAK " + kakaoAdminKey);

        MultiValueMap<String, String> body = new LinkedMultiValueMap<>();
        body.add("target_id_type", "user_id");
        body.add("target_id", socialId);

        try {
            HttpEntity<MultiValueMap<String, String>> entity = new HttpEntity<>(body, headers);
            // 응답 본문 무시
            restTemplate.postForLocation(url, entity);
            log.info("Kakao unlink success.");
        } catch (Exception e) {
            log.warn("Kakao unlink failed. error={}", e.getClass().getSimpleName());
            // 연결 끊기에 실패하더라도 DB 삭제는 진행 (유저의 탈퇴 의도 존중)
        }
    }

    private void revokeApple(String savedToken) {
        if (savedToken == null || savedToken.isBlank() || !appleAuthClient.isConfigured()) {
            log.warn("Apple refresh token or private key not provided. Skipping Apple revocation.");
            return;
        }

        try {
            AppleRefreshToken refreshToken = AppleRefreshToken.parse(savedToken);
            appleAuthClient.revokeToken(refreshToken.clientId(), refreshToken.token());
            log.info("Apple revoke success.");
        } catch (Exception e) {
            log.warn("Apple revocation failed. error={}", e.getClass().getSimpleName());
        }
    }

    private void revokeGoogle(String refreshToken) {
        if (refreshToken == null || refreshToken.isBlank()) {
            log.warn("Google refresh token not provided. Skipping Google revocation.");
            return;
        }

        try {
            MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
            form.add("token", refreshToken);
            restTemplate.postForLocation("https://oauth2.googleapis.com/revoke", form);
            log.info("Google revoke success.");
        } catch (Exception e) {
            log.warn("Google revocation failed. error={}", e.getClass().getSimpleName());
        }
    }
}
