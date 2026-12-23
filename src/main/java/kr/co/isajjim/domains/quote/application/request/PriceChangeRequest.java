package kr.co.isajjim.domains.quote.application.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record PriceChangeRequest(
        @Schema(description = "바꿀 총금액(원)", example = "500000")
        @NotNull @Positive @Max(100_000_000)
        Long price,

        @Schema(description = "바뀐 이유", example = "사다리차가 추가로 필요합니다.")
        @NotBlank @Size(max = 500)
        String reason
) {
}
