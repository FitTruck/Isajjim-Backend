package kr.co.isajjim.domains.quote.application.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record PartnerQuoteSendRequest(
        @Schema(description = "이사 총금액(원)", example = "450000")
        @NotNull @Positive @Max(100_000_000)
        Long price,

        @Schema(description = "고객에게 보낼 설명", example = "포장 자재와 사다리차 비용을 포함한 금액입니다.")
        @Size(max = 2000)
        String message
) {
}
