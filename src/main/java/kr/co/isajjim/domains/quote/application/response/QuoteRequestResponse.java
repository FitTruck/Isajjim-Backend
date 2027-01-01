package kr.co.isajjim.domains.quote.application.response;

import io.swagger.v3.oas.annotations.media.Schema;
import kr.co.isajjim.domains.payment.application.response.PaymentSummaryResponse;
import kr.co.isajjim.domains.quote.domain.constant.CanceledBy;
import kr.co.isajjim.domains.quote.domain.constant.QuoteRequestStatus;
import kr.co.isajjim.domains.user.domain.constant.MovingScale;
import lombok.Builder;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

@Builder
public record QuoteRequestResponse(
        @Schema(description = "견적 요청 ID", example = "1")
        Long quoteRequestId,

        @Schema(description = "견적서 ID", example = "1")
        Long estimateId,

        @Schema(description = "요청 상태", example = "OPEN")
        QuoteRequestStatus status,

        @Schema(description = "이사 날짜", example = "2027-01-15")
        LocalDate movingDate,

        @Schema(description = "이사 규모", example = "SMALL")
        MovingScale movingScale,

        @Schema(description = "출발 지역", example = "서울 강남구 테헤란로")
        String startArea,

        @Schema(description = "도착 지역", example = "경기 성남시 판교로")
        String endArea,

        @Schema(description = "요청을 받은 업체 수", example = "10")
        int partnerCount,

        @Schema(description = "업체가 견적을 보낼 수 있는 기한")
        LocalDateTime expiresAt,

        @Schema(description = "지금 견적을 더 받을 수 있는지", example = "true")
        boolean acceptingQuotes,

        @Schema(description = "받은 견적. 고를 수 있는 견적은 최대 5개이며, 그날 다른 이사가 예약된 업체의 견적은 세지 않습니다.")
        List<CustomerQuoteResponse> quotes,

        @Schema(description = "이사 비용 결제 상태")
        PaymentSummaryResponse payment,

        @Schema(description = "결제해야 하는 기한. 지나면 예약이 자동으로 취소됩니다. 기한이 없거나 결제했으면 null")
        LocalDateTime paymentDueAt,

        @Schema(description = "고객이 답하지 않으면 이사가 자동으로 완료되는 시각. 대상이 아니면 null")
        LocalDateTime autoCompleteAt,

        @Schema(description = "고객이 문제를 알린 시각")
        LocalDateTime issueReportedAt,

        @Schema(description = "이사를 완료한 시각")
        LocalDateTime completedAt,

        @Schema(description = "취소한 쪽", example = "CUSTOMER")
        CanceledBy canceledBy,

        @Schema(description = "취소 이유")
        String cancelReason,

        @Schema(description = "요청한 시각")
        LocalDateTime createdDate
) {
}
