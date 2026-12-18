package kr.co.isajjim.global.config.properties;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties(prefix = "jwt")
public record JwtProperties(
        @NotBlank String secret,
        @NotNull @Valid AccessTokenProperties accessToken,
        @NotNull @Valid RefreshTokenProperties refreshToken
) {
    public record AccessTokenProperties(@Min(1000) long expirationTime) {}

    public record RefreshTokenProperties(
            @Min(1000) long expirationTime,
            @PositiveOrZero long reissueLimitDays
    ) {}
}
