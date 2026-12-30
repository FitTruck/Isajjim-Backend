package kr.co.isajjim.global.security.properties.apple;

import kr.co.isajjim.global.security.properties.OidcClientProperties;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.List;

@Getter
@RequiredArgsConstructor
@ConfigurationProperties(prefix = "oauth2.client.provider.apple")
public class AppleOidcProperties implements OidcClientProperties {
	private final String jwksUri;
	private final String issuer;
	/** 사용자앱과 업체앱의 번들 ID. 앱에서 로그인하면 ID 토큰의 aud가 번들 ID다. */
	private final List<String> audiences;
	private final String teamId;
	private final String keyId;
	private final String privateKey;
}
