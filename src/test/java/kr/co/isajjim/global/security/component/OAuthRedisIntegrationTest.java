package kr.co.isajjim.global.security.component;

import jakarta.servlet.http.Cookie;
import kr.co.isajjim.domains.refreshtoken.domain.service.RefreshTokenService;
import kr.co.isajjim.global.config.jackson.JacksonConfig;
import kr.co.isajjim.global.exception.BaseException;
import kr.co.isajjim.global.security.ResourceRateLimiter;
import kr.co.isajjim.global.security.properties.OAuth2RedirectProperties;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.oauth2.core.endpoint.OAuth2AuthorizationRequest;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.*;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@EnabledIfEnvironmentVariable(named = "ISAJJIM_REDIS_TEST_PORT", matches = "[0-9]+")
class OAuthRedisIntegrationTest {

    private static LettuceConnectionFactory factory;
    private static StringRedisTemplate redis;

    @BeforeAll
    static void connect() {
        factory = new LettuceConnectionFactory("127.0.0.1", Integer.parseInt(System.getenv("ISAJJIM_REDIS_TEST_PORT")));
        factory.afterPropertiesSet();
        redis = new StringRedisTemplate(factory);
    }

    @AfterAll
    static void close() {
        factory.destroy();
    }

    @DisplayName("같은 토큰으로 동시에 재발급하면 하나만 성공하고, 로그아웃해도 다른 기기의 세션은 유지된다.")
    @Test
    void onlyOneConcurrentRefreshWinsAndLogoutDoesNotRevokeOtherDevices() throws Exception {
        var service = new RefreshTokenService(redis, 2);
        long id = ThreadLocalRandom.current().nextLong(1_000_000_000_000L, Long.MAX_VALUE);
        Instant expires = Instant.now().plusSeconds(60);
        ExecutorService executor = Executors.newFixedThreadPool(8);
        try {
            service.create(id, "original", expires);
            service.create(id, "another-device", expires.plusSeconds(120));
            List<Callable<Boolean>> contenders = new ArrayList<>();
            for (int i = 0; i < 16; i++) {
                contenders.add(() -> service.rotate(id, "original", UUID.randomUUID().toString(), expires));
            }
            int successes = 0;
            for (Future<Boolean> result : executor.invokeAll(contenders)) {
                if (result.get(5, TimeUnit.SECONDS)) {
                    successes++;
                }
            }
            assertThat(successes).isOne();
            assertThat(service.isActive(id, "original")).isFalse();
            assertThat(service.isActive(id, "another-device")).isTrue();
            assertThat(redis.getExpire("auth:sessions:" + id)).isGreaterThan(120);
            service.revoke(id, "another-device");
            assertThat(service.isActive(id, "another-device")).isFalse();
            assertThat(redis.opsForZSet().size("auth:sessions:" + id)).isOne();
        } finally {
            executor.shutdownNow();
            service.deleteAllRefreshToken(id);
        }
        assertThat(redis.hasKey("auth:sessions:" + id)).isFalse();
    }

    @DisplayName("세션 수가 한도를 넘으면 가장 먼저 만료되는 세션을 지우고, 방금 발급한 세션은 남긴다.")
    @Test
    void boundsSessionsByExpiryWithoutEvictingTheJustIssuedToken() {
        var service = new RefreshTokenService(redis, 2);
        long id = ThreadLocalRandom.current().nextLong(1_000_000_000_000L, Long.MAX_VALUE);
        Instant expires = Instant.now().plusSeconds(60);
        try {
            service.create(id, "second", expires.plusSeconds(10));
            service.create(id, "first", expires);
            service.create(id, "third", expires.plusSeconds(20));
            assertThat(service.isActive(id, "first")).isFalse();
            assertThat(service.isActive(id, "second")).isTrue();
            assertThat(service.isActive(id, "third")).isTrue();
            service.create(id, "new", expires);
            assertThat(service.isActive(id, "new")).isTrue();
            assertThat(redis.opsForZSet().size("auth:sessions:" + id)).isEqualTo(2);
        } finally {
            service.deleteAllRefreshToken(id);
        }
    }

    @DisplayName("요청 한도는 사용자별 파일 수로 따로 계산되고, 시간이 지나면 초기화된다.")
    @Test
    void rateLimitsCountFilesIndependentlyPerUserAndExpire() {
        var limits = new ResourceRateLimiter(redis, 5, 2, 1, 1);
        long id = ThreadLocalRandom.current().nextLong(1_000_000_000_000L, Long.MAX_VALUE - 1);
        try {
            limits.analyze(id, 3);
            assertThatThrownBy(() -> limits.analyze(id, 3)).isInstanceOf(BaseException.class);
            limits.analyze(id, 2);
            limits.analyze(id + 1, 5);
            limits.upload(id, 2);
            limits.summarize(id);
            assertThatThrownBy(() -> limits.summarize(id)).isInstanceOf(BaseException.class);
            limits.movingRoute(id);
            assertThatThrownBy(() -> limits.movingRoute(id)).isInstanceOf(BaseException.class);
            assertThat(redis.getExpire("quota:analysis:" + id)).isBetween(1L, 60L);
        } finally {
            redis.delete(List.of("quota:analysis:" + id, "quota:analysis:" + (id + 1),
                    "quota:upload:" + id, "quota:summary:" + id, "quota:moving-route:" + id));
        }
    }

    @DisplayName("브라우저에는 로그인 요청 ID만 저장하고, 콜백은 state를 한 번만 사용할 수 있다.")
    @Test
    void browserStoresOnlyAnOpaqueIdAndCallbackConsumesStateExactlyOnce() {
        var destinations = new OAuth2RedirectProperties(List.of("https://app.example.org"), false);
        var repository = new HttpCookieOAuth2AuthorizationRequestRepository(redis,
                new JacksonConfig().objectMapper(), destinations);
        String destination = "https://app.example.org/oauth2/callback";
        var auth = OAuth2AuthorizationRequest.authorizationCode()
                .clientId("test-client").state("random-state").scope("profile")
                .authorizationUri("https://login.example.org/authorize")
                .redirectUri("https://api.example.org/login/oauth2/code/google")
                .attributes(Map.of("registration_id", "google", "code_verifier", "private-pkce"))
                .additionalParameters(Map.of("access_type", "offline")).build();
        var start = new MockHttpServletRequest();
        start.setParameter("redirect_uri", destination);
        var response = new MockHttpServletResponse();
        repository.saveAuthorizationRequest(auth, start, response);
        String header = response.getHeader("Set-Cookie");
        assertThat(header).contains("Secure", "HttpOnly", "SameSite=Lax", "Max-Age=600")
                .doesNotContain("private-pkce", "random-state", destination);
        String value = header.substring(header.indexOf('=') + 1, header.indexOf(';'));
        var callback = new MockHttpServletRequest();
        callback.setParameter("state", "incorrect");
        callback.setCookies(new Cookie(HttpCookieOAuth2AuthorizationRequestRepository.COOKIE, value),
                new Cookie("redirect_uri", "https://untrusted.invalid"));
        assertThat(repository.loadAuthorizationRequest(callback)).isNull();
        callback.setParameter("state", "random-state");
        var restored = repository.removeAuthorizationRequest(callback, new MockHttpServletResponse());
        assertThat(restored.getAttributes()).isEqualTo(auth.getAttributes());
        assertThat(restored.getAdditionalParameters()).isEqualTo(auth.getAdditionalParameters());
        assertThat(restored.getRedirectUri()).isEqualTo(auth.getRedirectUri());
        assertThat(callback.getAttribute(HttpCookieOAuth2AuthorizationRequestRepository.REDIRECT)).isEqualTo(destination);
        assertThat(repository.removeAuthorizationRequest(callback, new MockHttpServletResponse())).isNull();
    }
}
