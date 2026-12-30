package kr.co.isajjim.global.security.component;

import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import kr.co.isajjim.global.common.ResponseCode;
import kr.co.isajjim.global.security.constant.SocialProvider;
import kr.co.isajjim.global.security.properties.apple.AppleOidcProperties;
import kr.co.isajjim.global.security.properties.google.GoogleOidcProperties;
import kr.co.isajjim.global.security.properties.kakao.KakaoOidcProperties;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.ExpectedCount;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestTemplate;

import java.time.Instant;
import java.util.Date;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class OAuthOidcHelperTest {
    private static final String ISSUER = "https://identity.example.invalid";
    private static final String KAKAO_ISSUER = "https://kakao.example.invalid";
    private static final String APPLE_ISSUER = "https://apple.example.invalid";
    private static final String KEYS = ISSUER + "/keys";
    private static RSAKey signingKey;
    private OAuthOidcHelper oidc;
    private MockRestServiceServer server;

    @BeforeAll
    static void keys() throws Exception {
        signingKey = new RSAKeyGenerator(2048).keyID("current").generate();
    }

    @BeforeEach
    void setUp() {
        var http = new RestTemplate();
        server = MockRestServiceServer.bindTo(http).build();
        oidc = new OAuthOidcHelper(
                new KakaoOidcProperties(KEYS, "other-client", KAKAO_ISSUER, List.of("customer-app", "partner-app")),
                new GoogleOidcProperties(KEYS, "client", "unused", ISSUER),
                new AppleOidcProperties(KEYS, APPLE_ISSUER, List.of("com.isajjim", "com.isajjim.partner"), "", "", ""), http);
    }

    @DisplayName("서명이 올바른 ID 토큰은 통과하고, 공개 키는 재사용한다.")
    @Test
    void acceptsSignedIdentityAndReusesKeys() throws Exception {
        server.expect(requestTo(KEYS)).andRespond(withSuccess(jwks(), MediaType.APPLICATION_JSON));
        String token = sign(claims(), signingKey);
        assertThat(oidc.getPayload(SocialProvider.GOOGLE, token).sub()).isEqualTo("subject");
        assertThat(oidc.getPayload(SocialProvider.GOOGLE, token).name()).isEqualTo("name");
        server.verify();
    }

    @DisplayName("웹, 사용자앱, 업체앱의 카카오 앱 키로 받은 ID 토큰은 통과하고, 등록하지 않은 앱 키로 받은 토큰은 거부한다.")
    @Test
    void acceptsOnlyRegisteredKakaoAppKeys() throws Exception {
        server.expect(ExpectedCount.manyTimes(), requestTo(KEYS))
                .andRespond(withSuccess(jwks(), MediaType.APPLICATION_JSON));
        for (String appKey : List.of("other-client", "customer-app", "partner-app")) {
            String token = sign(claims().issuer(KAKAO_ISSUER).audience(appKey), signingKey);
            assertThat(oidc.getPayload(SocialProvider.KAKAO, token).aud()).isEqualTo(appKey);
        }
        for (String appKey : List.of("unregistered-app", "")) {
            String token = sign(claims().issuer(KAKAO_ISSUER).audience(appKey), signingKey);
            assertThatThrownBy(() -> oidc.getPayload(SocialProvider.KAKAO, token))
                    .extracting("responseCode").isEqualTo(ResponseCode.INVALID_JWT_TOKEN);
        }
    }

    @DisplayName("사용자앱과 업체앱에서 받은 Apple ID 토큰은 통과하고, 다른 앱에서 받은 토큰은 거부한다.")
    @Test
    void acceptsOnlyOurAppleApps() throws Exception {
        server.expect(ExpectedCount.manyTimes(), requestTo(KEYS))
                .andRespond(withSuccess(jwks(), MediaType.APPLICATION_JSON));
        for (String bundleId : List.of("com.isajjim", "com.isajjim.partner")) {
            String token = sign(claims().issuer(APPLE_ISSUER).audience(bundleId), signingKey);
            assertThat(oidc.getPayload(SocialProvider.APPLE, token).aud()).isEqualTo(bundleId);
        }
        String token = sign(claims().issuer(APPLE_ISSUER).audience("com.other"), signingKey);
        assertThatThrownBy(() -> oidc.getPayload(SocialProvider.APPLE, token))
                .extracting("responseCode").isEqualTo(ResponseCode.INVALID_JWT_TOKEN);
    }

    @DisplayName("신뢰할 수 없는 서명이나 잘못된 클레임을 가진 ID 토큰은 거부한다.")
    @Test
    void rejectsUntrustedSignaturesAndInvalidClaims() throws Exception {
        server.expect(ExpectedCount.manyTimes(), requestTo(KEYS))
                .andRespond(withSuccess(jwks(), MediaType.APPLICATION_JSON));
        RSAKey other = new RSAKeyGenerator(2048).keyID("current").generate();
        var invalid = List.of(
                sign(claims(), other),
                sign(claims().audience("untrusted-client"), signingKey),
                sign(claims().audience(List.of("client", "other")), signingKey),
                sign(claims().claim("azp", "wrong-party"), signingKey),
                sign(claims().issuer("https://other.example.invalid"), signingKey),
                sign(claims().subject(""), signingKey),
                sign(claims().expirationTime(Date.from(Instant.now().minusSeconds(1))), signingKey),
                sign(claims().issueTime(Date.from(Instant.now().plusSeconds(90))), signingKey),
                sign(claims().expirationTime(null), signingKey),
                "invalid");
        for (String token : invalid) {
            assertThatThrownBy(() -> oidc.getPayload(SocialProvider.GOOGLE, token))
                    .extracting("responseCode").isEqualTo(ResponseCode.INVALID_JWT_TOKEN);
        }
        server.verify();
    }

    private JWTClaimsSet.Builder claims() {
        return new JWTClaimsSet.Builder().audience("client").issuer(ISSUER).subject("subject")
                .claim("name", "name").issueTime(new Date())
                .expirationTime(Date.from(Instant.now().plusSeconds(300)));
    }

    private String jwks() {
        return new JWKSet(signingKey.toPublicJWK()).toString();
    }

    private String sign(JWTClaimsSet.Builder claims, RSAKey key) throws Exception {
        var header = new JWSHeader.Builder(JWSAlgorithm.RS256).keyID(key.getKeyID()).build();
        var token = new SignedJWT(header, claims.build());
        token.sign(new RSASSASigner(key));
        return token.serialize();
    }
}
