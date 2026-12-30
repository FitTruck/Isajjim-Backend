package kr.co.isajjim.global.security.component;

import com.google.firebase.FirebaseApp;
import com.google.genai.Client;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import jakarta.servlet.http.Cookie;
import kr.co.isajjim.domains.refreshtoken.domain.service.RefreshTokenService;
import kr.co.isajjim.domains.user.domain.constant.UserStatus;
import kr.co.isajjim.domains.user.persistence.repository.UserRepository;
import kr.co.isajjim.global.security.constant.SocialProvider;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.util.UriComponentsBuilder;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@EnabledIfEnvironmentVariable(named = "ISAJJIM_REDIS_TEST_PORT", matches = "[0-9]+")
class OAuthLoginIntegrationTest {

    private static final String RETURN_URL = "http://localhost:8081/oauth2/callback";
    private static final String ID = UUID.randomUUID().toString();
    private static HttpServer provider;

    @Autowired private MockMvc mvc;
    @Autowired private UserRepository users;
    @Autowired private RefreshTokenService sessions;
    @Autowired private JdbcTemplate jdbc;
    @MockitoBean private FirebaseApp firebase;
    @MockitoBean private Client gemini;

    @DynamicPropertySource
    static void configureProviders(DynamicPropertyRegistry properties) throws IOException {
        provider = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        String base = "http://127.0.0.1:" + provider.getAddress().getPort();
        for (SocialProvider social : SocialProvider.values()) {
            String id = social.getRegistrationId();
            String prefix = "spring.security.oauth2.client.provider." + id;
            properties.add(prefix + ".authorization-uri", () -> base + "/authorize");
            properties.add(prefix + ".token-uri", () -> base + "/token");
            properties.add(prefix + ".user-info-uri", () -> base + "/" + id);
        }
        provider.createContext("/token", request -> reply(request, """
                {"access_token":"provider-token","token_type":"Bearer","expires_in":600,
                 "refresh_token":"provider-refresh"}
                """));
        provider.createContext("/google", request -> reply(request, """
                {"sub":"%s","name":"tester","email":"test@example.org"}
                """.formatted(ID)));
        provider.createContext("/kakao", request -> reply(request, """
                {"id":"%s","kakao_account":{"profile":{"nickname":"tester"}}}
                """.formatted(ID)));
        provider.createContext("/naver", request -> reply(request, """
                {"response":{"id":"%s","name":"tester"}}
                """.formatted(ID)));
        provider.start();
    }

    private static void reply(HttpExchange request, String json) throws IOException {
        try (request) {
            request.getRequestBody().readAllBytes();
            byte[] bytes = json.getBytes(StandardCharsets.UTF_8);
            request.getResponseHeaders().set("Content-Type", "application/json");
            request.sendResponseHeaders(200, bytes.length);
            request.getResponseBody().write(bytes);
        }
    }

    @AfterAll
    static void stopProvider() {
        if (provider != null) {
            provider.stop(0);
        }
    }

    @DisplayName("웹 소셜 로그인은 state를 요청한 브라우저에 묶고, 소셜 토큰을 암호화해 저장한다.")
    @ParameterizedTest
    @EnumSource(SocialProvider.class)
    void loginBindsStateToBrowserAndEncryptsProviderToken(SocialProvider social) throws Exception {
        String id = social.getRegistrationId();
        var start = mvc.perform(get("/oauth2/authorization/" + id).secure(true).param("redirect_uri", RETURN_URL))
                .andExpect(status().isFound()).andReturn().getResponse();
        var authorization = UriComponentsBuilder.fromUriString(start.getRedirectedUrl()).build();
        assertThat(authorization.getHost()).isEqualTo("127.0.0.1");
        String state = URLDecoder.decode(authorization.getQueryParams().getFirst("state"), StandardCharsets.UTF_8);
        assertThat(state).isNotBlank();
        Cookie cookie = start.getCookie(HttpCookieOAuth2AuthorizationRequestRepository.COOKIE);
        assertThat(cookie).isNotNull();
        assertThat(cookie.isHttpOnly()).isTrue();
        assertThat(cookie.getSecure()).isTrue();

        String path = "/login/oauth2/code/" + id;
        try {
            var result = mvc.perform(get(path).secure(true).cookie(cookie).param("state", state).param("code", "test"))
                    .andExpect(status().isFound()).andExpect(header().string("Cache-Control", "no-store"))
                    .andReturn().getResponse();
            URI redirect = URI.create(result.getRedirectedUrl());
            assertThat(redirect.getQuery()).isNull();
            assertThat(redirect.toString()).startsWith(RETURN_URL + "#accessToken=").contains("&refreshToken=");
            String access = redirect.getFragment().split("&")[0].substring("accessToken=".length());
            mvc.perform(get("/api/v1/auth/agree-terms").header("Authorization", "Bearer " + access))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.data").value(false));
            var user = users.findBySocialProviderAndSocialId(social, ID).orElseThrow();
            assertThat(user.getStatus()).isEqualTo(UserStatus.PENDING);
            assertThat(user.getName()).isEqualTo("tester");
            assertThat(user.getSocialRefreshToken()).isEqualTo("provider-refresh");
            String stored = jdbc.queryForObject("select social_refresh_token from users where user_id = ?",
                    String.class, user.getId());
            assertThat(stored).isNotBlank().doesNotContain("provider-refresh");

            mvc.perform(get(path).secure(true).cookie(cookie).param("state", state).param("code", "test"))
                    .andExpect(status().isUnauthorized()).andExpect(header().doesNotExist("Location"));
        } finally {
            users.findBySocialProviderAndSocialId(social, ID).ifPresent(user -> {
                sessions.deleteAllRefreshToken(user.getId());
                users.deleteById(user.getId());
            });
        }
    }

    @DisplayName("로그인 제한 시간이 지난 뒤 돌아온 브라우저에는 다시 로그인하는 방법을 안내한다.")
    @Test
    void expiredLoginShowsGuideToBrowser() throws Exception {
        var expired = get("/login/oauth2/code/google").secure(true).param("state", "expired").param("code", "test");

        mvc.perform(expired.accept(MediaType.TEXT_HTML))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentType("text/html;charset=UTF-8"))
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(content().string(containsString("로그인을 다시 시작해 주세요")));
    }

    @DisplayName("브라우저가 아닌 요청에는 로그인 실패를 한글이 깨지지 않는 JSON으로 알린다.")
    @Test
    void expiredLoginReturnsReadableJsonToOtherClients() throws Exception {
        mvc.perform(get("/login/oauth2/code/google").secure(true).param("state", "expired").param("code", "test"))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentType("application/json;charset=UTF-8"))
                .andExpect(jsonPath("$.code").value("AUTH-002"));
    }
}
