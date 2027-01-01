package kr.co.isajjim.domains.quote.application.response;

import io.swagger.v3.oas.annotations.media.Schema;
import kr.co.isajjim.domains.quote.domain.constant.PartnerQuoteStatus;
import lombok.Builder;

import java.time.LocalDateTime;

@Builder
public record CustomerQuoteResponse(
        @Schema(description = "견적 ID", example = "1")
        Long quoteId,

        @Schema(description = "업체의 유저 ID. 채팅방을 열 때 targetId로 사용합니다.", example = "7")
        Long partnerId,

        @Schema(description = "업체명", example = "이삿찜 이사")
        String companyName,

        @Schema(description = "업체 소개")
        String introduction,

        @Schema(description = "업체 연락처. 예약된 업체만 공개합니다.", example = "02-1234-5678")
        String contactPhone,

        @Schema(description = "견적 상태", example = "SENT")
        PartnerQuoteStatus status,

        @Schema(description = "이사 총금액(원)", example = "450000")
        Long price,

        @Schema(description = "업체가 남긴 설명")
        String message,

        @Schema(description = "업체가 요청한 변경 금액. 답할 것이 없으면 null", example = "500000")
        Long proposedPrice,

        @Schema(description = "금액 변경 이유")
        String proposedReason,

        @Schema(description = "견적을 보낸 시각")
        LocalDateTime sentAt,

        @Schema(description = "업체가 그날 다른 이사를 예약했거나 쉬어서 고를 수 없는지 여부. 5개 제한에 세지 않습니다.", example = "false")
        boolean dayBooked
) {
}
