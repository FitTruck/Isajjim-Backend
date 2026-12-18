package kr.co.isajjim.domains.estimate.application.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record EstimateFurnitureUpdateRequest(

        @Schema(
                description = "가구 ID",
                example = "1"
        )
        @NotNull @Positive
        Long furnitureId,

        @Schema(
                description = "가구 수량",
                example = "1"
        )
        @NotNull
        @Min(0)
        @Max(100)
        Integer quantity
) {
}
