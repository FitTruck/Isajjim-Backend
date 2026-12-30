package kr.co.isajjim.global.security.properties;

import java.util.List;

public interface OidcClientProperties {
	String getJwksUri();

	String getIssuer();

	/** ID 토큰을 받을 수 있는 앱 키 목록 */
	List<String> getAudiences();
}
