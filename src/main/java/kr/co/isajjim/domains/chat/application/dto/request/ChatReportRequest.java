package kr.co.isajjim.domains.chat.application.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import kr.co.isajjim.domains.chat.domain.constant.ReportReason;

public record ChatReportRequest(
        @Schema(description = "신고 이유", example = "OFF_APP_DEAL")
        @NotNull
        ReportReason reason,

        @Schema(description = "자세한 설명", example = "앱 밖에서 현금으로 계약하자고 했습니다.")
        @Size(max = 1000)
        String detail
) {
}
