package kr.co.isajjim.global.security.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import tools.jackson.databind.PropertyNamingStrategies.SnakeCaseStrategy;
import tools.jackson.databind.annotation.JsonNaming;

@JsonIgnoreProperties(ignoreUnknown = true)
@JsonNaming(SnakeCaseStrategy.class)
public record GoogleTokenResponse(
                String accessToken,
                Long expiresIn,
                String refreshToken,
                String scope,
                String tokenType,
                String idToken) {
}
