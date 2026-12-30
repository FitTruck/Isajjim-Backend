package kr.co.isajjim.domains.quote.application.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import kr.co.isajjim.domains.quote.domain.constant.QuoteRequestStatus;

public record CustomerQuoteCancelRequest(
        @Schema(description = "취소 이유. 상대방에게 전달됩니다.", example = "이사 날짜가 바뀌었습니다.")
        @NotBlank @Size(max = 500)
        String reason,

        @Schema(description = "화면에서 확인한 상태. 그사이 상태가 바뀌었으면 취소하지 않습니다. 보내지 않으면 확인하지 않습니다.",
                example = "OPEN", nullable = true)
        QuoteRequestStatus expectedStatus
) {
}
