package kr.co.isajjim.domains.payment.application.response;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Builder;

@Builder
public record PaymentReadyResponse(
        @Schema(description = "주문 ID", example = "moving_a1b2c3d4")
        String orderId,

        @Schema(description = "결제창에 표시할 이름", example = "이사 비용")
        String orderName,

        @Schema(description = "결제할 금액(원). 이미 낸 돈이 있으면 차액입니다.", example = "400000")
        Long amount,

        @Schema(description = "토스 클라이언트 키")
        String clientKey,

        @Schema(description = "결제 성공 뒤 돌아갈 주소. 설정하지 않았으면 null")
        String successUrl,

        @Schema(description = "결제 실패 뒤 돌아갈 주소. 설정하지 않았으면 null")
        String failUrl
) {
}
