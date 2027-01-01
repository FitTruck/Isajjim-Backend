package kr.co.isajjim.domains.quote.application.response;

import io.swagger.v3.oas.annotations.media.Schema;
import kr.co.isajjim.domains.quote.domain.constant.CanceledBy;
import kr.co.isajjim.domains.quote.domain.constant.PartnerQuoteStatus;
import kr.co.isajjim.domains.user.domain.constant.MovingScale;
import lombok.Builder;

import java.time.LocalDate;
import java.time.LocalDateTime;

@Builder
public record PartnerQuoteRequestResponse(
        @Schema(description = "견적 요청 ID", example = "1")
        Long quoteRequestId,

        @Schema(description = "우리 업체의 진행 상태", example = "RECEIVED")
        PartnerQuoteStatus status,

        @Schema(description = "이사 날짜", example = "2027-01-15")
        LocalDate movingDate,

        @Schema(description = "이사 규모", example = "SMALL")
        MovingScale movingScale,

        @Schema(description = "출발 지역", example = "서울 강남구 테헤란로")
        String startArea,

        @Schema(description = "도착 지역", example = "경기 성남시 판교로")
        String endArea,

        @Schema(description = "견적을 보낼 수 있는 기한")
        LocalDateTime expiresAt,

        @Schema(description = "지금 견적을 새로 보내거나 고칠 수 있는지", example = "true")
        boolean canSendQuote,

        @Schema(description = "같은 날 예약된 다른 이사가 있어 견적을 보낼 수 없는지 여부", example = "false")
        boolean dayBooked,

        @Schema(description = "그날이 쉬는 날이라 견적을 보낼 수 없는지 여부", example = "false")
        boolean dayClosed,

        @Schema(description = "이 이사에 필요한 트럭이 부족해 견적을 보낼 수 없는지 여부", example = "false")
        boolean shortOfTrucks,

        @Schema(description = "고객의 유저 ID. 견적을 보낸 뒤 공개하며, 채팅방을 열 때 targetId로 사용합니다.", example = "3")
        Long customerId,

        @Schema(description = "보낸 금액(원)", example = "450000")
        Long price,

        @Schema(description = "보낸 설명")
        String message,

        @Schema(description = "고객의 답을 기다리는 변경 금액", example = "500000")
        Long proposedPrice,

        @Schema(description = "금액 변경 이유")
        String proposedReason,

        @Schema(description = "고객이 이사에 문제가 있다고 알린 시각. 관리자가 확인하는 동안 자동 완료가 멈춥니다.")
        LocalDateTime issueReportedAt,

        @Schema(description = "이사를 완료한 시각")
        LocalDateTime completedAt,

        @Schema(description = "예약을 취소한 쪽", example = "CUSTOMER")
        CanceledBy canceledBy,

        @Schema(description = "예약 취소 이유")
        String cancelReason,

        @Schema(description = "요청을 받은 시각")
        LocalDateTime createdDate
) {
}
