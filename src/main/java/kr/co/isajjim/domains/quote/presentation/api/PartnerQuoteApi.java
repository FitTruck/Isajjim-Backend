package kr.co.isajjim.domains.quote.presentation.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import kr.co.isajjim.domains.quote.application.request.PartnerQuoteSendRequest;
import kr.co.isajjim.domains.quote.application.request.PriceChangeRequest;
import kr.co.isajjim.domains.quote.application.request.QuoteCancelRequest;
import kr.co.isajjim.domains.quote.application.response.PartnerQuoteRequestDetailResponse;
import kr.co.isajjim.domains.quote.application.response.PartnerQuoteRequestResponse;
import kr.co.isajjim.domains.quote.domain.constant.PartnerQuoteStatus;
import kr.co.isajjim.global.annotation.swagger.*;
import kr.co.isajjim.global.common.ApiResponse;
import kr.co.isajjim.global.common.ResponseCode;
import kr.co.isajjim.global.security.auth.CustomUserDetails;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;

import java.time.LocalDate;
import java.util.List;

@Tag(name = "Partner Quote", description = "파트너 - 받은 견적 요청과 이사 관리 API")
public interface PartnerQuoteApi {

    @Operation(
            summary = "받은 견적 요청 목록",
            description = "최신순으로 조회합니다. status로 새 요청(RECEIVED), 보낸 견적(SENT), 예약(SELECTED), 완료(COMPLETED) 등을 나눠 볼 수 있습니다. sort는 지원하지 않습니다."
    )
    @ApiResponseExplanations(
            success = @ApiSuccessResponseExplanation(
                    responseClass = PartnerQuoteRequestResponse.class,
                    description = "처리 성공"
            ),
            errors = {
                    @ApiErrorResponseExplanation(exceptionCode = ResponseCode.FORBIDDEN)
            }
    )
    @PageableAsQueryParam
    ResponseEntity<ApiResponse<Page<PartnerQuoteRequestResponse>>> getQuoteRequests(
            @RequestParam(required = false) PartnerQuoteStatus status,
            @Parameter(hidden = true) Pageable pageable,
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails user
    );

    @Operation(
            summary = "예약된 이사 일정",
            description = "기간 안에 예약된 이사를 날짜순으로 조회합니다. 최대 366일입니다."
    )
    @ApiResponseExplanations(
            success = @ApiSuccessResponseExplanation(
                    responseClass = PartnerQuoteRequestResponse.class,
                    description = "처리 성공"
            ),
            errors = {
                    @ApiErrorResponseExplanation(exceptionCode = ResponseCode.FORBIDDEN),
                    @ApiErrorResponseExplanation(exceptionCode = ResponseCode.INVALID_METHOD_ARGUMENT)
            }
    )
    ResponseEntity<ApiResponse<List<PartnerQuoteRequestResponse>>> getSchedule(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails user
    );

    @Operation(
            summary = "견적 요청 상세",
            description = "사진, 가구, 트럭, 층 정보를 조회합니다. 정확한 주소와 고객 이름은 예약된 뒤에 보입니다."
    )
    @ApiResponseExplanations(
            success = @ApiSuccessResponseExplanation(
                    responseClass = PartnerQuoteRequestDetailResponse.class,
                    description = "처리 성공"
            ),
            errors = {
                    @ApiErrorResponseExplanation(exceptionCode = ResponseCode.FORBIDDEN),
                    @ApiErrorResponseExplanation(exceptionCode = ResponseCode.NOT_FOUND_QUOTE_REQUEST)
            }
    )
    ResponseEntity<ApiResponse<PartnerQuoteRequestDetailResponse>> getQuoteRequest(
            @PathVariable Long quoteRequestId,
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails user
    );

    @Operation(
            summary = "견적 보내기와 수정",
            description = "견적을 보냅니다. 이미 보냈으면 새 값으로 바꿉니다. 비용은 없습니다. 앱 결제가 켜져 있으면 정산 계좌를 먼저 등록해야 합니다."
    )
    @ApiResponseExplanations(
            success = @ApiSuccessResponseExplanation(
                    responseClass = PartnerQuoteRequestResponse.class,
                    description = "처리 성공"
            ),
            errors = {
                    @ApiErrorResponseExplanation(exceptionCode = ResponseCode.FORBIDDEN),
                    @ApiErrorResponseExplanation(exceptionCode = ResponseCode.NOT_FOUND_QUOTE_REQUEST),
                    @ApiErrorResponseExplanation(exceptionCode = ResponseCode.INVALID_METHOD_ARGUMENT),
                    @ApiErrorResponseExplanation(exceptionCode = ResponseCode.SETTLEMENT_ACCOUNT_REQUIRED),
                    @ApiErrorResponseExplanation(exceptionCode = ResponseCode.QUOTE_CLOSED),
                    @ApiErrorResponseExplanation(exceptionCode = ResponseCode.DAY_ALREADY_BOOKED),
                    @ApiErrorResponseExplanation(exceptionCode = ResponseCode.DAY_CLOSED),
                    @ApiErrorResponseExplanation(exceptionCode = ResponseCode.NOT_ENOUGH_TRUCKS)
            }
    )
    ResponseEntity<ApiResponse<PartnerQuoteRequestResponse>> sendQuote(
            @PathVariable Long quoteRequestId,
            @RequestBody @Valid PartnerQuoteSendRequest request,
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails user
    );

    @Operation(
            summary = "보낸 견적 거두기",
            description = "고객이 고르기 전에만 가능하며, 기한 안에 다시 보낼 수 있습니다."
    )
    @ApiResponseExplanations(
            success = @ApiSuccessResponseExplanation(
                    responseClass = PartnerQuoteRequestResponse.class,
                    description = "처리 성공"
            ),
            errors = {
                    @ApiErrorResponseExplanation(exceptionCode = ResponseCode.FORBIDDEN),
                    @ApiErrorResponseExplanation(exceptionCode = ResponseCode.NOT_FOUND_QUOTE_REQUEST),
                    @ApiErrorResponseExplanation(exceptionCode = ResponseCode.INVALID_QUOTE_STATUS)
            }
    )
    ResponseEntity<ApiResponse<PartnerQuoteRequestResponse>> withdrawQuote(
            @PathVariable Long quoteRequestId,
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails user
    );

    @Operation(
            summary = "견적 요청 거절",
            description = "견적을 보내지 않겠다고 표시합니다. 고객에게는 알리지 않습니다."
    )
    @ApiResponseExplanations(
            success = @ApiSuccessResponseExplanation(
                    responseClass = PartnerQuoteRequestResponse.class,
                    description = "처리 성공"
            ),
            errors = {
                    @ApiErrorResponseExplanation(exceptionCode = ResponseCode.FORBIDDEN),
                    @ApiErrorResponseExplanation(exceptionCode = ResponseCode.NOT_FOUND_QUOTE_REQUEST),
                    @ApiErrorResponseExplanation(exceptionCode = ResponseCode.INVALID_QUOTE_STATUS)
            }
    )
    ResponseEntity<ApiResponse<PartnerQuoteRequestResponse>> declineQuoteRequest(
            @PathVariable Long quoteRequestId,
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails user
    );

    @Operation(
            summary = "금액 변경 요청",
            description = "예약된 뒤 조건이 바뀌었을 때 총금액 변경을 요청합니다. 고객이 동의해야 적용됩니다."
    )
    @ApiResponseExplanations(
            success = @ApiSuccessResponseExplanation(
                    responseClass = PartnerQuoteRequestResponse.class,
                    description = "처리 성공"
            ),
            errors = {
                    @ApiErrorResponseExplanation(exceptionCode = ResponseCode.FORBIDDEN),
                    @ApiErrorResponseExplanation(exceptionCode = ResponseCode.NOT_FOUND_QUOTE_REQUEST),
                    @ApiErrorResponseExplanation(exceptionCode = ResponseCode.INVALID_METHOD_ARGUMENT),
                    @ApiErrorResponseExplanation(exceptionCode = ResponseCode.INVALID_QUOTE_STATUS)
            }
    )
    ResponseEntity<ApiResponse<PartnerQuoteRequestResponse>> proposePriceChange(
            @PathVariable Long quoteRequestId,
            @RequestBody @Valid PriceChangeRequest request,
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails user
    );

    @Operation(
            summary = "예약 취소",
            description = "예약된 이사를 취소하고 이유를 고객에게 전달합니다."
    )
    @ApiResponseExplanations(
            success = @ApiSuccessResponseExplanation(
                    responseClass = PartnerQuoteRequestResponse.class,
                    description = "처리 성공"
            ),
            errors = {
                    @ApiErrorResponseExplanation(exceptionCode = ResponseCode.FORBIDDEN),
                    @ApiErrorResponseExplanation(exceptionCode = ResponseCode.NOT_FOUND_QUOTE_REQUEST),
                    @ApiErrorResponseExplanation(exceptionCode = ResponseCode.INVALID_METHOD_ARGUMENT),
                    @ApiErrorResponseExplanation(exceptionCode = ResponseCode.INVALID_QUOTE_STATUS)
            }
    )
    ResponseEntity<ApiResponse<PartnerQuoteRequestResponse>> cancelReservation(
            @PathVariable Long quoteRequestId,
            @RequestBody @Valid QuoteCancelRequest request,
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails user
    );

    @Operation(
            summary = "이사 완료 확인 요청",
            description = "이사 당일부터 고객에게 '이사 완료'를 눌러 달라는 알림을 보냅니다. 상태는 바뀌지 않습니다."
    )
    @ApiResponseExplanations(
            success = @ApiSuccessResponseExplanation(description = "처리 성공"),
            errors = {
                    @ApiErrorResponseExplanation(exceptionCode = ResponseCode.FORBIDDEN),
                    @ApiErrorResponseExplanation(exceptionCode = ResponseCode.NOT_FOUND_QUOTE_REQUEST),
                    @ApiErrorResponseExplanation(exceptionCode = ResponseCode.INVALID_QUOTE_STATUS),
                    @ApiErrorResponseExplanation(exceptionCode = ResponseCode.MOVING_NOT_STARTED)
            }
    )
    ResponseEntity<ApiResponse<Void>> requestCompletion(
            @PathVariable Long quoteRequestId,
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails user
    );
}
