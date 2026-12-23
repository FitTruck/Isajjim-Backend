package kr.co.isajjim.domains.quote.application.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record QuoteCancelRequest(
        @Schema(description = "취소 이유. 상대방에게 전달됩니다.", example = "이사 날짜가 바뀌었습니다.")
        @NotBlank @Size(max = 500)
        String reason
) {
}
