package kr.co.isajjim.domains.payment.application.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record SettlementAccountRequest(
        @Schema(description = "은행 이름", example = "국민은행")
        @NotBlank @Size(max = 50)
        String bankName,

        @Schema(description = "계좌번호. 숫자만 받습니다.", example = "12345678901234")
        @NotNull @Pattern(regexp = "\\d{8,20}")
        String accountNumber,

        @Schema(description = "예금주", example = "이사찜익스프레스")
        @NotBlank @Size(max = 100)
        String holderName
) {
}
