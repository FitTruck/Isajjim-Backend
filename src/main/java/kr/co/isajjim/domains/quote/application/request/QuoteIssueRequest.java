package kr.co.isajjim.domains.quote.application.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record QuoteIssueRequest(
        @Schema(description = "문제 내용", example = "냉장고 문이 찌그러졌어요.")
        @NotBlank
        @Size(max = 1000)
        String detail
) {
}
