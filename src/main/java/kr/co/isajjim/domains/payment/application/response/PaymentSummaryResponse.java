package kr.co.isajjim.domains.payment.application.response;

import io.swagger.v3.oas.annotations.media.Schema;
import kr.co.isajjim.domains.payment.persistence.entity.MovingPayment;

import java.util.Collection;

public record PaymentSummaryResponse(
        @Schema(description = "낸 금액에서 환불을 뺀 금액(원)", example = "400000")
        long paidAmount,

        @Schema(description = "더 내야 할 금액(원)", example = "0")
        long unpaidAmount,

        @Schema(description = "환불한 금액(원). 처리 중인 환불도 포함합니다.", example = "0")
        long refundAmount,

        @Schema(description = "결제 승인을 확인하는 중인지", example = "false")
        boolean confirming
) {
    // price는 예약된 견적의 금액. 예약이 없으면 0.
    public static PaymentSummaryResponse of(Collection<MovingPayment> payments, long price) {
        long paid = payments.stream().mapToLong(MovingPayment::paidAmount).sum();
        return new PaymentSummaryResponse(paid, Math.max(0, price - paid),
                payments.stream().mapToLong(MovingPayment::getRefundAmount).sum(),
                payments.stream().anyMatch(MovingPayment::isConfirming));
    }
}
