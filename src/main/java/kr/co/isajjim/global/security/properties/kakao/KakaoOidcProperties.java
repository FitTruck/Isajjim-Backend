package kr.co.isajjim.global.security.properties.kakao;

import kr.co.isajjim.global.security.properties.OidcClientProperties;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.List;
import java.util.stream.Stream;

@Getter
@RequiredArgsConstructor
@ConfigurationProperties(prefix = "oauth2.client.provider.kakao")
public class KakaoOidcProperties implements OidcClientProperties {
	private final String jwksUri;
	private final String secret;
	private final String issuer;
	private final List<String> nativeAppKeys;

	// 카카오 SDK로 로그인하면 ID 토큰의 aud가 REST API 키가 아니라 앱마다 다른 네이티브 앱 키다.
	@Override
	public List<String> getAudiences() {
		return Stream.concat(Stream.of(secret), nativeAppKeys.stream()).toList();
	}
}
