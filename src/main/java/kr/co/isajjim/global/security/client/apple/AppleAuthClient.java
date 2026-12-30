package kr.co.isajjim.global.security.client.apple;

import io.jsonwebtoken.Jwts;
import kr.co.isajjim.global.security.dto.AppleTokenResponse;
import kr.co.isajjim.global.security.properties.apple.AppleOidcProperties;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;

import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.PrivateKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Date;

@Component
@RequiredArgsConstructor
public class AppleAuthClient {

    private static final String AUTH_URL = "https://appleid.apple.com/auth/";
    private static final Duration CLIENT_SECRET_LIFETIME = Duration.ofMinutes(5);

    private final RestClient restClient;
    private final AppleOidcProperties properties;

    /** 팀 ID, 키 ID, 비밀 키가 모두 있어야 Apple 서버를 호출할 수 있다. */
    public boolean isConfigured() {
        return StringUtils.hasText(properties.getTeamId()) && StringUtils.hasText(properties.getKeyId())
                && StringUtils.hasText(properties.getPrivateKey());
    }

    public AppleTokenResponse getToken(String clientId, String code) {
        MultiValueMap<String, String> formData = clientForm(clientId);
        formData.add("code", code);
        formData.add("grant_type", "authorization_code");

        return restClient.post()
                .uri(AUTH_URL + "token")
                .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .body(formData)
                .retrieve()
                .body(AppleTokenResponse.class);
    }

    public void revokeToken(String clientId, String refreshToken) {
        MultiValueMap<String, String> formData = clientForm(clientId);
        formData.add("token", refreshToken);
        formData.add("token_type_hint", "refresh_token");

        restClient.post()
                .uri(AUTH_URL + "revoke")
                .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .body(formData)
                .retrieve()
                .toBodilessEntity();
    }

    private MultiValueMap<String, String> clientForm(String clientId) {
        MultiValueMap<String, String> formData = new LinkedMultiValueMap<>();
        formData.add("client_id", clientId);
        formData.add("client_secret", createClientSecret(clientId));
        return formData;
    }

    // Apple은 고정된 비밀 값 대신 비밀 키로 서명한 JWT를 받는다. aud는 배열이 아니라 문자열이어야 한다.
    private String createClientSecret(String clientId) {
        Instant now = Instant.now();
        return Jwts.builder()
                .header().keyId(properties.getKeyId()).and()
                .issuer(properties.getTeamId())
                .subject(clientId)
                .audience().single(properties.getIssuer())
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plus(CLIENT_SECRET_LIFETIME)))
                .signWith(readPrivateKey(), Jwts.SIG.ES256)
                .compact();
    }

    private PrivateKey readPrivateKey() {
        // .p8 파일의 머리말과 줄바꿈은 있어도 되고 없어도 된다.
        String encoded = properties.getPrivateKey().replaceAll("-----[A-Z ]+-----|\\\\n|\\s", "");
        try {
            return KeyFactory.getInstance("EC")
                    .generatePrivate(new PKCS8EncodedKeySpec(Base64.getDecoder().decode(encoded)));
        } catch (GeneralSecurityException ex) {
            throw new IllegalStateException("Apple 비밀 키 형식이 올바르지 않습니다.", ex);
        }
    }
}
