package kr.co.isajjim.domains.quote.application.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;

public record QuoteSelectRequest(
        @Schema(description = "선택한 견적 ID", example = "1")
        @NotNull
        Long quoteId,

        @Schema(description = "화면에서 확인한 금액. 그사이 업체가 금액을 바꿨으면 거절됩니다.", example = "450000")
        @NotNull
        Long price
) {
}
