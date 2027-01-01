package kr.co.isajjim.domains.quote.application.response;

import io.swagger.v3.oas.annotations.media.Schema;
import kr.co.isajjim.domains.quote.persistence.entity.QuoteRequest;

import java.time.LocalDate;
import java.time.LocalDateTime;

public record QuoteIssueResponse(
        @Schema(description = "견적 요청 ID", example = "1")
        Long quoteRequestId,

        @Schema(description = "고객 ID", example = "1")
        Long customerId,

        @Schema(description = "이사 날짜", example = "2027-01-15")
        LocalDate movingDate,

        @Schema(description = "고객이 적은 문제 내용")
        String detail,

        @Schema(description = "문제를 알린 시각")
        LocalDateTime reportedAt
) {
    public static QuoteIssueResponse from(QuoteRequest request) {
        return new QuoteIssueResponse(request.getId(), request.getCustomerId(), request.getMovingDate(),
                request.getIssueDetail(), request.getIssueReportedAt());
    }
}
