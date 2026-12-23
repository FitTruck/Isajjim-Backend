package kr.co.isajjim.domains.payment.application.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record PaymentConfirmRequest(
        @Schema(description = "토스가 돌려준 결제 키")
        @NotBlank @Size(max = 200)
        String paymentKey,

        @Schema(description = "결제 준비에서 받은 주문 ID", example = "moving_a1b2c3d4")
        @NotBlank @Size(max = 64)
        String orderId,

        @Schema(description = "결제 금액(원)", example = "400000")
        @NotNull @Positive
        Long amount
) {
}
