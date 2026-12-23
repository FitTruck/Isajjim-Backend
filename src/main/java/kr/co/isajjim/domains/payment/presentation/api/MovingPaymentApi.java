package kr.co.isajjim.domains.payment.presentation.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import kr.co.isajjim.domains.payment.application.request.PaymentConfirmRequest;
import kr.co.isajjim.domains.payment.application.response.PaymentReadyResponse;
import kr.co.isajjim.global.annotation.swagger.*;
import kr.co.isajjim.global.common.ApiResponse;
import kr.co.isajjim.global.common.ResponseCode;
import kr.co.isajjim.global.security.auth.CustomUserDetails;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;

@Tag(name = "Moving Payment", description = "고객 - 이사 비용 결제 API")
public interface MovingPaymentApi {

    @Operation(
            summary = "결제 준비",
            description = "예약된 이사에서 더 내야 할 금액으로 주문을 만듭니다. 받은 값으로 토스 결제창을 엽니다. 가상계좌는 지원하지 않습니다."
    )
    @ApiResponseExplanations(
            success = @ApiSuccessResponseExplanation(
                    responseClass = PaymentReadyResponse.class,
                    description = "처리 성공"
            ),
            errors = {
                    @ApiErrorResponseExplanation(exceptionCode = ResponseCode.PAYMENT_NOT_AVAILABLE),
                    @ApiErrorResponseExplanation(exceptionCode = ResponseCode.NOT_FOUND_QUOTE_REQUEST),
                    @ApiErrorResponseExplanation(exceptionCode = ResponseCode.INVALID_QUOTE_STATUS),
                    @ApiErrorResponseExplanation(exceptionCode = ResponseCode.PAYMENT_IN_PROGRESS),
                    @ApiErrorResponseExplanation(exceptionCode = ResponseCode.NOTHING_TO_PAY)
            }
    )
    ResponseEntity<ApiResponse<PaymentReadyResponse>> ready(
            @PathVariable Long quoteRequestId,
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails user
    );

    @Operation(
            summary = "결제 승인",
            description = "결제창에서 인증을 마친 뒤 호출합니다. CREDIT-005를 받으면 같은 값으로 다시 호출합니다. 여러 번 호출해도 한 번만 결제됩니다."
    )
    @ApiResponseExplanations(
            success = @ApiSuccessResponseExplanation(
                    description = "처리 성공"
            ),
            errors = {
                    @ApiErrorResponseExplanation(exceptionCode = ResponseCode.NOT_FOUND_QUOTE_REQUEST),
                    @ApiErrorResponseExplanation(exceptionCode = ResponseCode.NOT_FOUND_PAYMENT),
                    @ApiErrorResponseExplanation(exceptionCode = ResponseCode.INVALID_METHOD_ARGUMENT),
                    @ApiErrorResponseExplanation(exceptionCode = ResponseCode.INVALID_QUOTE_STATUS),
                    @ApiErrorResponseExplanation(exceptionCode = ResponseCode.PAYMENT_AMOUNT_CHANGED),
                    @ApiErrorResponseExplanation(exceptionCode = ResponseCode.PAYMENT_IN_PROGRESS),
                    @ApiErrorResponseExplanation(exceptionCode = ResponseCode.PAYMENT_FAILED),
                    @ApiErrorResponseExplanation(exceptionCode = ResponseCode.TOSS_PAYMENT_CONFIRM_FAILED)
            }
    )
    ResponseEntity<ApiResponse<Void>> confirm(
            @PathVariable Long quoteRequestId,
            @RequestBody @Valid PaymentConfirmRequest request,
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails user
    );
}
