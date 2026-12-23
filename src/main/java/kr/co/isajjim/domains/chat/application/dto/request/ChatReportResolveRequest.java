package kr.co.isajjim.domains.chat.application.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ChatReportResolveRequest(
        @Schema(description = "처리 내용", example = "업체에 경고했습니다.")
        @NotBlank @Size(max = 1000)
        String resolution
) {
}
