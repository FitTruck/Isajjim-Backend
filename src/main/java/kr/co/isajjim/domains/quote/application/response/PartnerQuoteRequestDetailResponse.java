package kr.co.isajjim.domains.quote.application.response;

import io.swagger.v3.oas.annotations.media.Schema;
import kr.co.isajjim.domains.payment.application.response.PaymentSummaryResponse;
import kr.co.isajjim.domains.estimate.application.response.EstimateDetailResponse;

public record PartnerQuoteRequestDetailResponse(
        @Schema(description = "요청 요약과 보낸 견적")
        PartnerQuoteRequestResponse request,

        @Schema(description = "고객 이름. 예약된 뒤에만 공개합니다.", example = "홍길동")
        String customerName,

        @Schema(description = "사진, 가구, 트럭, 층 등 견적서 내용. 정확한 주소는 예약된 동안만 공개합니다. 요청이 마감·취소됐거나 고객이 탈퇴했으면 null")
        EstimateDetailResponse estimate,

        @Schema(description = "고객의 결제 상태. 예약됐거나 완료된 업체에만 보입니다.")
        PaymentSummaryResponse payment
) {
}
