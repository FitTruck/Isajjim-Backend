package kr.co.isajjim.global.security.dto;

import tools.jackson.databind.PropertyNamingStrategies.SnakeCaseStrategy;
import tools.jackson.databind.annotation.JsonNaming;

@JsonNaming(SnakeCaseStrategy.class)
public record GoogleTokenResponse(
                String accessToken,
                Long expiresIn,
                String refreshToken,
                String scope,
                String tokenType,
                String idToken) {
}
