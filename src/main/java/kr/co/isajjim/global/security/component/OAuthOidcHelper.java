package kr.co.isajjim.global.security.component;

import kr.co.isajjim.global.common.ResponseCode;
import kr.co.isajjim.global.exception.BaseException;
import kr.co.isajjim.global.security.constant.SocialProvider;
import kr.co.isajjim.global.security.dto.OidcPayload;
import kr.co.isajjim.global.security.properties.OidcClientProperties;
import kr.co.isajjim.global.security.properties.google.GoogleOidcProperties;
import kr.co.isajjim.global.security.properties.kakao.KakaoOidcProperties;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestTemplate;

import java.time.Instant;
import java.util.Map;

@Component
public class OAuthOidcHelper {

    private record Provider(JwtDecoder decoder, OidcClientProperties properties) {}

    private final Map<SocialProvider, Provider> providers;

    public OAuthOidcHelper(KakaoOidcProperties kakao, GoogleOidcProperties google, RestTemplate http) {
        this.providers = Map.of(
                SocialProvider.KAKAO, provider(kakao, http),
                SocialProvider.GOOGLE, provider(google, http));
    }

    private Provider provider(OidcClientProperties properties, RestTemplate http) {
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withJwkSetUri(properties.getJwksUri())
                .jwsAlgorithm(SignatureAlgorithm.RS256)
                .restOperations(http)
                .build();
        decoder.setJwtValidator(JwtValidators.createDefaultWithIssuer(properties.getIssuer()));
        return new Provider(decoder, properties);
    }

    public OidcPayload getPayload(SocialProvider provider, String idToken) {
        Provider client = providers.get(provider);
        if (client == null) {
            throw new BaseException(ResponseCode.NOT_SUPPORTED_SOCIAL_PROVIDER);
        }
        try {
            Jwt jwt = client.decoder().decode(idToken);
            String expected = client.properties().getSecret();
            String authorizedParty = jwt.getClaimAsString("azp");
            Instant now = Instant.now();
            if (!StringUtils.hasText(expected) || jwt.getAudience() == null || !jwt.getAudience().contains(expected)
                    || (jwt.getAudience().size() > 1 && authorizedParty == null)
                    || (authorizedParty != null && !expected.equals(authorizedParty))
                    || !StringUtils.hasText(jwt.getSubject()) || jwt.getExpiresAt() == null
                    || !jwt.getExpiresAt().isAfter(now) || jwt.getIssuedAt() == null
                    || jwt.getIssuedAt().isAfter(now.plusSeconds(60))) {
                throw new BaseException(ResponseCode.INVALID_JWT_TOKEN);
            }
            String name = jwt.getClaimAsString("name");
            if (!StringUtils.hasText(name)) {
                name = jwt.getClaimAsString("nickname");
            }
            return new OidcPayload(client.properties().getIssuer(), expected, jwt.getSubject(),
                    jwt.getClaimAsString("email"), StringUtils.hasText(name) ? name : "User");
        } catch (JwtException | IllegalArgumentException ex) {
            throw new BaseException(ResponseCode.INVALID_JWT_TOKEN);
        }
    }
}
