package kr.co.isajjim.domains.chat.application.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;
import kr.co.isajjim.domains.quote.domain.constant.PartnerQuoteStatus;
import kr.co.isajjim.domains.quote.persistence.entity.PartnerQuote;
import kr.co.isajjim.domains.quote.persistence.entity.QuoteRequest;

import java.time.LocalDate;

public record ChatQuoteResponse(
        @Schema(description = "견적 요청 ID", example = "1")
        Long quoteRequestId,

        @Schema(description = "업체의 진행 상태", example = "SENT")
        PartnerQuoteStatus status,

        @Schema(description = "이사 날짜", example = "2027-01-15")
        LocalDate movingDate,

        @Schema(description = "출발 지역", example = "서울 강남구 테헤란로")
        String startArea,

        @Schema(description = "도착 지역", example = "경기 성남시 판교로")
        String endArea,

        @Schema(description = "이사 총금액(원)", example = "450000")
        Long price
) {
    public static ChatQuoteResponse from(PartnerQuote quote) {
        QuoteRequest request = quote.getQuoteRequest();
        return new ChatQuoteResponse(request.getId(), quote.getStatus(), request.getMovingDate(),
                request.getStartArea(), request.getEndArea(), quote.getPrice());
    }
}
