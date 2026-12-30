package kr.co.isajjim.global.security.component;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.security.oauth2.client.registration.InMemoryClientRegistrationRepository;
import org.springframework.security.oauth2.core.AuthorizationGrantType;

import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

class CustomOAuth2AuthorizationRequestResolverTest {

    private final CustomOAuth2AuthorizationRequestResolver resolver = new CustomOAuth2AuthorizationRequestResolver(
            new InMemoryClientRegistrationRepository(Stream.of("kakao", "naver", "google").map(this::client).toList()));

    @DisplayName("다른 계정으로 로그인하면 소셜 로그인에서 계정을 다시 고르게 한다.")
    @ParameterizedTest
    @CsvSource({"kakao,prompt=select_account", "google,prompt=select_account", "naver,auth_type=reauthenticate"})
    void switchAccountAsksForAccountAgain(String provider, String expected) {
        assertThat(authorizationUri(provider, "true")).contains(expected);
    }

    @DisplayName("일반 로그인은 계정을 다시 고르게 하지 않는다.")
    @ParameterizedTest
    @ValueSource(strings = {"kakao", "naver", "google"})
    void ordinaryLoginKeepsAccount(String provider) {
        assertThat(authorizationUri(provider, null)).doesNotContain("prompt=", "auth_type=");
    }

    @DisplayName("계정을 다시 골라도 구글 갱신 토큰을 요청한다.")
    @Test
    void googleKeepsOfflineAccess() {
        assertThat(authorizationUri("google", "true")).contains("access_type=offline");
    }

    private String authorizationUri(String provider, String switchAccount) {
        var request = new MockHttpServletRequest("GET", "/oauth2/authorization/" + provider);
        request.setServletPath("/oauth2/authorization/" + provider);
        if (switchAccount != null) request.setParameter("switch_account", switchAccount);
        return resolver.resolve(request).getAuthorizationRequestUri();
    }

    private ClientRegistration client(String id) {
        return ClientRegistration.withRegistrationId(id).clientId("client").clientSecret("secret")
                .authorizationGrantType(AuthorizationGrantType.AUTHORIZATION_CODE)
                .redirectUri("{baseUrl}/login/oauth2/code/{registrationId}")
                .authorizationUri("https://login.example/authorize").tokenUri("https://login.example/token").build();
    }
}
