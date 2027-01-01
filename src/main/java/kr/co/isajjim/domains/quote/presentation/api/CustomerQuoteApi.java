package kr.co.isajjim.domains.quote.presentation.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import kr.co.isajjim.domains.quote.application.request.CustomerQuoteCancelRequest;
import kr.co.isajjim.domains.quote.application.request.PriceChangeAnswerRequest;
import kr.co.isajjim.domains.quote.application.request.QuoteIssueRequest;
import kr.co.isajjim.domains.quote.application.request.QuoteSelectRequest;
import kr.co.isajjim.domains.quote.application.response.QuoteRequestResponse;
import kr.co.isajjim.global.annotation.swagger.*;
import kr.co.isajjim.global.common.ApiResponse;
import kr.co.isajjim.global.common.ResponseCode;
import kr.co.isajjim.global.security.auth.CustomUserDetails;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;

@Tag(name = "Quote Request", description = "고객 - 업체 견적 요청과 선택 API")
public interface CustomerQuoteApi {

    @Operation(
            summary = "업체 견적 요청",
            description = "조건에 맞는 업체를 최대 20곳 골라 견적을 요청합니다. 이사 이틀 전까지 요청할 수 있습니다. 24시간 동안 최대 5개의 견적을 받으며, 그날 이사할 수 없게 된 업체의 견적은 세지 않습니다. 요청한 뒤에는 견적서를 수정할 수 없습니다."
    )
    @ApiResponseExplanations(
            success = @ApiSuccessResponseExplanation(
                    responseClass = QuoteRequestResponse.class,
                    description = "처리 성공"
            ),
            errors = {
                    @ApiErrorResponseExplanation(exceptionCode = ResponseCode.NOT_FOUND_ESTIMATE),
                    @ApiErrorResponseExplanation(exceptionCode = ResponseCode.FORBIDDEN),
                    @ApiErrorResponseExplanation(exceptionCode = ResponseCode.INCOMPLETE_ESTIMATE),
                    @ApiErrorResponseExplanation(exceptionCode = ResponseCode.INVALID_MOVING_DATE),
                    @ApiErrorResponseExplanation(exceptionCode = ResponseCode.UNSUPPORTED_REGION),
                    @ApiErrorResponseExplanation(exceptionCode = ResponseCode.NO_MATCHING_PARTNER),
                    @ApiErrorResponseExplanation(exceptionCode = ResponseCode.DUPLICATE_QUOTE_REQUEST),
                    @ApiErrorResponseExplanation(exceptionCode = ResponseCode.DAILY_QUOTE_REQUEST_LIMIT)
            }
    )
    ResponseEntity<ApiResponse<QuoteRequestResponse>> createQuoteRequest(
            @PathVariable Long estimateId,
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails user
    );

    @Operation(
            summary = "내 견적 요청 목록",
            description = "최신순으로 조회합니다. estimateId를 보내면 그 견적서의 요청만 조회합니다. sort는 지원하지 않습니다."
    )
    @ApiResponseExplanations(
            success = @ApiSuccessResponseExplanation(
                    responseClass = QuoteRequestResponse.class,
                    description = "처리 성공"
            ),
            errors = {
                    @ApiErrorResponseExplanation(exceptionCode = ResponseCode.UNAUTHORIZED)
            }
    )
    @PageableAsQueryParam
    ResponseEntity<ApiResponse<Page<QuoteRequestResponse>>> getQuoteRequests(
            @RequestParam(required = false) Long estimateId,
            @Parameter(hidden = true) Pageable pageable,
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails user
    );

    @Operation(
            summary = "견적 요청과 받은 견적 조회",
            description = "업체 비교 화면에 필요한 견적을 함께 조회합니다."
    )
    @ApiResponseExplanations(
            success = @ApiSuccessResponseExplanation(
                    responseClass = QuoteRequestResponse.class,
                    description = "처리 성공"
            ),
            errors = {
                    @ApiErrorResponseExplanation(exceptionCode = ResponseCode.NOT_FOUND_QUOTE_REQUEST)
            }
    )
    ResponseEntity<ApiResponse<QuoteRequestResponse>> getQuoteRequest(
            @PathVariable Long quoteRequestId,
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails user
    );

    @Operation(
            summary = "업체 선택",
            description = "견적 하나를 골라 예약합니다. 나머지 업체의 견적은 마감됩니다."
    )
    @ApiResponseExplanations(
            success = @ApiSuccessResponseExplanation(
                    responseClass = QuoteRequestResponse.class,
                    description = "처리 성공"
            ),
            errors = {
                    @ApiErrorResponseExplanation(exceptionCode = ResponseCode.NOT_FOUND_QUOTE_REQUEST),
                    @ApiErrorResponseExplanation(exceptionCode = ResponseCode.INVALID_METHOD_ARGUMENT),
                    @ApiErrorResponseExplanation(exceptionCode = ResponseCode.INVALID_QUOTE_STATUS),
                    @ApiErrorResponseExplanation(exceptionCode = ResponseCode.QUOTE_PRICE_CHANGED),
                    @ApiErrorResponseExplanation(exceptionCode = ResponseCode.PARTNER_FULLY_BOOKED),
                    @ApiErrorResponseExplanation(exceptionCode = ResponseCode.FORBIDDEN)
            }
    )
    ResponseEntity<ApiResponse<QuoteRequestResponse>> selectQuote(
            @PathVariable Long quoteRequestId,
            @RequestBody @Valid QuoteSelectRequest request,
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails user
    );

    @Operation(
            summary = "금액 변경에 답하기",
            description = "업체가 요청한 금액 변경에 동의하거나 거절합니다. 동의해야 금액이 바뀝니다."
    )
    @ApiResponseExplanations(
            success = @ApiSuccessResponseExplanation(
                    responseClass = QuoteRequestResponse.class,
                    description = "처리 성공"
            ),
            errors = {
                    @ApiErrorResponseExplanation(exceptionCode = ResponseCode.NOT_FOUND_QUOTE_REQUEST),
                    @ApiErrorResponseExplanation(exceptionCode = ResponseCode.INVALID_METHOD_ARGUMENT),
                    @ApiErrorResponseExplanation(exceptionCode = ResponseCode.INVALID_QUOTE_STATUS),
                    @ApiErrorResponseExplanation(exceptionCode = ResponseCode.QUOTE_PRICE_CHANGED)
            }
    )
    ResponseEntity<ApiResponse<QuoteRequestResponse>> answerPriceChange(
            @PathVariable Long quoteRequestId,
            @RequestBody @Valid PriceChangeAnswerRequest request,
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails user
    );

    @Operation(
            summary = "견적 요청 또는 예약 취소",
            description = "업체를 고르기 전의 요청과 예약된 이사를 취소합니다. 낸 돈은 모두 환불합니다. 예약은 이사 전날까지 취소할 수 있습니다. expectedStatus를 보내면 현재 상태가 다를 때 취소하지 않고 QUOTE-008을 돌려줍니다. 취소하면 견적서를 고쳐 다시 요청할 수 있습니다."
    )
    @ApiResponseExplanations(
            success = @ApiSuccessResponseExplanation(
                    responseClass = QuoteRequestResponse.class,
                    description = "처리 성공"
            ),
            errors = {
                    @ApiErrorResponseExplanation(exceptionCode = ResponseCode.NOT_FOUND_QUOTE_REQUEST),
                    @ApiErrorResponseExplanation(exceptionCode = ResponseCode.INVALID_METHOD_ARGUMENT),
                    @ApiErrorResponseExplanation(exceptionCode = ResponseCode.CANCEL_PERIOD_ENDED),
                    @ApiErrorResponseExplanation(exceptionCode = ResponseCode.INVALID_QUOTE_STATUS)
            }
    )
    ResponseEntity<ApiResponse<QuoteRequestResponse>> cancelQuoteRequest(
            @PathVariable Long quoteRequestId,
            @RequestBody @Valid CustomerQuoteCancelRequest request,
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails user
    );

    @Operation(
            summary = "이사 완료",
            description = "이사 당일부터 고객이 완료를 확인합니다. 동의하지 않은 금액 변경은 적용되지 않습니다."
    )
    @ApiResponseExplanations(
            success = @ApiSuccessResponseExplanation(
                    responseClass = QuoteRequestResponse.class,
                    description = "처리 성공"
            ),
            errors = {
                    @ApiErrorResponseExplanation(exceptionCode = ResponseCode.NOT_FOUND_QUOTE_REQUEST),
                    @ApiErrorResponseExplanation(exceptionCode = ResponseCode.INVALID_QUOTE_STATUS),
                    @ApiErrorResponseExplanation(exceptionCode = ResponseCode.PAYMENT_REQUIRED),
                    @ApiErrorResponseExplanation(exceptionCode = ResponseCode.PAYMENT_IN_PROGRESS),
                    @ApiErrorResponseExplanation(exceptionCode = ResponseCode.MOVING_NOT_STARTED)
            }
    )
    ResponseEntity<ApiResponse<QuoteRequestResponse>> completeMoving(
            @PathVariable Long quoteRequestId,
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails user
    );

    @Operation(
            summary = "이사 문제 알리기",
            description = "이사 당일부터 예약된 이사의 문제를 알립니다. 관리자가 처리할 때까지 자동 완료가 멈추고, 그사이 직접 완료할 수는 있습니다."
    )
    @ApiResponseExplanations(
            success = @ApiSuccessResponseExplanation(responseClass = QuoteRequestResponse.class, description = "접수 성공"),
            errors = {
                    @ApiErrorResponseExplanation(exceptionCode = ResponseCode.INVALID_METHOD_ARGUMENT),
                    @ApiErrorResponseExplanation(exceptionCode = ResponseCode.NOT_FOUND_QUOTE_REQUEST),
                    @ApiErrorResponseExplanation(exceptionCode = ResponseCode.INVALID_QUOTE_STATUS),
                    @ApiErrorResponseExplanation(exceptionCode = ResponseCode.MOVING_NOT_STARTED)
            }
    )
    ResponseEntity<ApiResponse<QuoteRequestResponse>> reportIssue(
            @PathVariable Long quoteRequestId,
            @RequestBody @Valid QuoteIssueRequest request,
            @AuthenticationPrincipal CustomUserDetails user
    );
}
