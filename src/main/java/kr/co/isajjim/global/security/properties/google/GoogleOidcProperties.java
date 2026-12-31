package kr.co.isajjim.global.security.properties.google;

import kr.co.isajjim.global.security.properties.OidcClientProperties;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.List;

@Getter
@RequiredArgsConstructor
@ConfigurationProperties(prefix = "oauth2.client.provider.google")
public class GoogleOidcProperties implements OidcClientProperties {
	private final String jwksUri;
	private final String secret;
	private final String clientSecret;
	private final String issuer;

	@Override
	public List<String> getAudiences() {
		return List.of(secret);
	}
}
