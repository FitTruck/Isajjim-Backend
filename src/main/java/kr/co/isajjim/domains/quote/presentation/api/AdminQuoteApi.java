package kr.co.isajjim.domains.quote.presentation.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import kr.co.isajjim.domains.quote.application.request.QuoteCancelRequest;
import kr.co.isajjim.domains.quote.application.response.QuoteIssueResponse;
import kr.co.isajjim.global.annotation.swagger.*;
import kr.co.isajjim.global.common.ApiResponse;
import kr.co.isajjim.global.common.ResponseCode;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;

@Tag(name = "Admin Quote", description = "관리자 - 예약된 이사 처리 API")
public interface AdminQuoteApi {

    @Operation(
            summary = "문제가 접수된 이사 목록",
            description = "고객이 문제를 알린 뒤 아직 완료하거나 취소하지 않은 이사를 먼저 접수된 순서로 조회합니다."
    )
    @ApiResponseExplanations(
            success = @ApiSuccessResponseExplanation(responseClass = QuoteIssueResponse.class, description = "조회 성공"),
            errors = {
                    @ApiErrorResponseExplanation(exceptionCode = ResponseCode.FORBIDDEN)
            }
    )
    ResponseEntity<ApiResponse<Page<QuoteIssueResponse>>> getIssues(
            Pageable pageable
    );

    @Operation(
            summary = "이사 완료 처리",
            description = "고객이 완료를 누르지 않은 이사를 확인한 뒤 완료합니다. 이사 당일부터, 결제가 끝난 예약만 완료할 수 있고 업체 정산이 생깁니다."
    )
    @ApiResponseExplanations(
            success = @ApiSuccessResponseExplanation(description = "처리 성공"),
            errors = {
                    @ApiErrorResponseExplanation(exceptionCode = ResponseCode.FORBIDDEN),
                    @ApiErrorResponseExplanation(exceptionCode = ResponseCode.NOT_FOUND_QUOTE_REQUEST),
                    @ApiErrorResponseExplanation(exceptionCode = ResponseCode.INVALID_QUOTE_STATUS),
                    @ApiErrorResponseExplanation(exceptionCode = ResponseCode.MOVING_NOT_STARTED),
                    @ApiErrorResponseExplanation(exceptionCode = ResponseCode.PAYMENT_REQUIRED),
                    @ApiErrorResponseExplanation(exceptionCode = ResponseCode.PAYMENT_IN_PROGRESS)
            }
    )
    ResponseEntity<ApiResponse<Void>> completeMoving(
            @PathVariable Long quoteRequestId
    );

    @Operation(
            summary = "예약 취소 처리",
            description = "업체가 오지 않은 경우처럼 고객이 직접 취소할 수 없는 예약을 취소하고 낸 돈을 모두 환불합니다."
    )
    @ApiResponseExplanations(
            success = @ApiSuccessResponseExplanation(description = "처리 성공"),
            errors = {
                    @ApiErrorResponseExplanation(exceptionCode = ResponseCode.FORBIDDEN),
                    @ApiErrorResponseExplanation(exceptionCode = ResponseCode.NOT_FOUND_QUOTE_REQUEST),
                    @ApiErrorResponseExplanation(exceptionCode = ResponseCode.INVALID_METHOD_ARGUMENT),
                    @ApiErrorResponseExplanation(exceptionCode = ResponseCode.INVALID_QUOTE_STATUS)
            }
    )
    ResponseEntity<ApiResponse<Void>> cancelReservation(
            @PathVariable Long quoteRequestId,
            @RequestBody @Valid QuoteCancelRequest request
    );
}
