package kr.co.isajjim.global.security.component;

import kr.co.isajjim.global.config.jackson.JacksonConfig;
import kr.co.isajjim.global.security.properties.OAuth2RedirectProperties;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.io.IOException;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class OAuth2ResponseHandlerTest {

    private final OAuth2RedirectProperties redirects = new OAuth2RedirectProperties(List.of(
            "https://app.example.org", "isajjim://oauth2/callback", "isajjim-partner://oauth2/callback", "http://localhost:8081", "http://remote.example.org"), false);
    private final OAuth2ResponseHandler handler = new OAuth2ResponseHandler(new JacksonConfig().objectMapper(), redirects);

    @DisplayName("허용되지 않은 리다이렉트 주소로는 토큰을 전달하지 않는다.")
    @ParameterizedTest
    @ValueSource(strings = {"isajjim://other/callback", "isajjim-partner://other/callback", "isajjim://oauth2/callback?state=fake",
            "https://app.example.org@untrusted.invalid/oauth2/callback", "https://x@app.example.org/oauth2/callback",
            "https://app.example.org/other", "https://app.example.org/oauth2/callback#fragment",
            "https://app.example.org:9090/oauth2/callback", "//app.example.org/oauth2/callback", "http://remote.example.org/oauth2/callback", "bad uri"})
    void invalidRedirectNeverReceivesCredentials(String destination) throws IOException {
        var response = redirect(destination);
        assertThat(response.getStatus()).isEqualTo(400);
        assertThat(response.getHeader("Location")).isNull();
        assertThat(response.getContentAsString()).doesNotContain("test-access", "test-refresh");
    }

    @DisplayName("관리자 페이지에는 토큰을 URL fragment로만 전달하고, 앱에는 기존 방식으로 전달한다.")
    @Test
    void adminUsesOnlyFragmentWhileMobileContractIsPreserved() throws IOException {
        var admin = redirect("https://app.example.org/admin/index.html");
        assertThat(admin.getHeader("Location")).isEqualTo("https://app.example.org/admin/index.html#accessToken=test-access");
        var mobile = redirect("isajjim://oauth2/callback");
        assertThat(redirect("isajjim-partner://oauth2/callback").getHeader("Location"))
                .startsWith("isajjim-partner://oauth2/callback?").contains("refreshToken=");
        assertThat(mobile.getHeader("Location")).startsWith("isajjim://oauth2/callback?")
                .contains("accessToken=test-access", "refreshToken=test-refresh");
        assertThat(mobile.getHeader("Cache-Control")).isEqualTo("no-store");
    }

    @DisplayName("브라우저로 가는 토큰은 쿼리 파라미터에 담기지 않고, 기존 방식은 설정을 켤 때만 사용한다.")
    @Test
    void browserTokensDoNotAppearInHttpQueryAndLegacyModeIsExplicit() throws IOException {
        String destination = "https://app.example.org/oauth2/callback";
        assertThat(redirect(destination).getHeader("Location"))
                .isEqualTo(destination + "#accessToken=test-access&refreshToken=test-refresh");
        var legacy = new OAuth2ResponseHandler(new JacksonConfig().objectMapper(),
                new OAuth2RedirectProperties(redirects.allowedRedirectUris(), true));
        var request = new MockHttpServletRequest();
        request.setAttribute(HttpCookieOAuth2AuthorizationRequestRepository.REDIRECT, destination);
        var response = new MockHttpServletResponse();
        legacy.sendRedirectOrJson(request, response, Map.of("accessToken", "test-access",
                "refreshToken", "test-refresh"), 200, Map.of());
        assertThat(response.getHeader("Location")).startsWith(destination + "?")
                .contains("accessToken=test-access", "refreshToken=test-refresh");
    }

    private MockHttpServletResponse redirect(String destination) throws IOException {
        var request = new MockHttpServletRequest();
        request.setAttribute(HttpCookieOAuth2AuthorizationRequestRepository.REDIRECT, destination);
        var response = new MockHttpServletResponse();
        handler.sendRedirectOrJson(request, response, Map.of("accessToken", "test-access",
                "refreshToken", "test-refresh"), 200, Map.of());
        return response;
    }
}
