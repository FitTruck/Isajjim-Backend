package kr.co.isajjim.domains.payment.application.response;

import io.swagger.v3.oas.annotations.media.Schema;
import kr.co.isajjim.domains.payment.domain.constant.SettlementStatus;
import lombok.Builder;

import java.time.LocalDate;
import java.time.LocalDateTime;

@Builder
public record SettlementResponse(
        @Schema(description = "정산 ID", example = "1")
        Long settlementId,

        @Schema(description = "견적 요청 ID", example = "1")
        Long quoteRequestId,

        @Schema(description = "고객이 낸 금액(원)", example = "400000")
        Long paidAmount,

        @Schema(description = "수수료(원)", example = "40000")
        Long feeAmount,

        @Schema(description = "업체가 받을 금액(원)", example = "360000")
        Long payoutAmount,

        @Schema(description = "정산 상태", example = "PENDING")
        SettlementStatus status,

        @Schema(description = "지급 예정일. 이사 완료 뒤 3영업일이며 공휴일은 반영하지 않습니다.", example = "2027-01-20")
        LocalDate dueDate,

        @Schema(description = "지급한 시각")
        LocalDateTime paidOutAt
) {
}
