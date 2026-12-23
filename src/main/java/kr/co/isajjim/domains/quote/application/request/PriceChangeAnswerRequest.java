package kr.co.isajjim.domains.quote.application.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;

public record PriceChangeAnswerRequest(
        @Schema(description = "동의 여부", example = "true")
        @NotNull
        Boolean accepted,

        @Schema(description = "화면에서 확인한 변경 금액. 그사이 업체가 다시 바꿨으면 거절됩니다.", example = "500000")
        @NotNull
        Long price
) {
}
