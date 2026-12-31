package kr.co.isajjim.global.security.client.apple;

import com.nimbusds.jose.crypto.ECDSAVerifier;
import com.nimbusds.jwt.SignedJWT;
import kr.co.isajjim.global.security.properties.apple.AppleOidcProperties;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.mock.http.client.MockClientHttpRequest;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import org.springframework.web.util.UriComponentsBuilder;

import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.interfaces.ECPublicKey;
import java.security.spec.ECGenParameterSpec;
import java.util.Base64;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class AppleAuthClientTest {

    @DisplayName("인증 코드를 보낼 때 우리 키로 서명한 값을 함께 보내면 토큰을 받고, 같은 앱 이름으로 연결을 끊는다.")
    @Test
    void signsClientSecretForTokenAndRevocation() throws Exception {
        // given
        var generator = KeyPairGenerator.getInstance("EC");
        generator.initialize(new ECGenParameterSpec("secp256r1"));
        KeyPair keys = generator.generateKeyPair();
        String pem = "-----BEGIN PRIVATE KEY-----\n" + Base64.getMimeEncoder().encodeToString(keys.getPrivate().getEncoded())
                + "\n-----END PRIVATE KEY-----\n";
        var builder = RestClient.builder();
        var server = MockRestServiceServer.bindTo(builder).build();
        var client = new AppleAuthClient(builder.build(), new AppleOidcProperties("https://appleid.apple.com/auth/keys",
                "https://appleid.apple.com", List.of("com.isajjim"), "TEAM", "KEY", pem));
        server.expect(requestTo("https://appleid.apple.com/auth/token")).andExpect(request -> {
            var form = UriComponentsBuilder.newInstance().query(((MockClientHttpRequest) request).getBodyAsString())
                    .build().getQueryParams().toSingleValueMap();
            assertThat(form).containsEntry("client_id", "com.isajjim").containsEntry("code", "code")
                    .containsEntry("grant_type", "authorization_code");
            verifySecret(form.get("client_secret"), (ECPublicKey) keys.getPublic());
        }).andRespond(withSuccess("{\"access_token\":\"a\",\"refresh_token\":\"r\",\"id_token\":\"i\"}", MediaType.APPLICATION_JSON));
        server.expect(requestTo("https://appleid.apple.com/auth/revoke")).andExpect(request ->
                assertThat(((MockClientHttpRequest) request).getBodyAsString()).startsWith("client_id=com.isajjim&")
                        .contains("token=r", "token_type_hint=refresh_token")).andRespond(withSuccess());

        // when
        var token = client.getToken("com.isajjim", "code");
        client.revokeToken("com.isajjim", token.refreshToken());

        // then
        assertThat(token.idToken()).isEqualTo("i");
        server.verify();
    }

    private void verifySecret(String secret, ECPublicKey key) {
        try {
            var jwt = SignedJWT.parse(secret);
            assertThat(jwt.verify(new ECDSAVerifier(key))).isTrue();
            assertThat(jwt.getHeader().getKeyID()).isEqualTo("KEY");
            assertThat(jwt.getHeader().getAlgorithm().getName()).isEqualTo("ES256");
            assertThat(jwt.getPayload().toJSONObject()).containsEntry("iss", "TEAM").containsEntry("sub", "com.isajjim")
                    .containsEntry("aud", "https://appleid.apple.com");
        } catch (Exception ex) {
            throw new AssertionError(ex);
        }
    }
}
