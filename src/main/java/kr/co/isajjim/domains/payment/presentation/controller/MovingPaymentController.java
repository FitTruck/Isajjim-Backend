package kr.co.isajjim.domains.payment.presentation.controller;

import jakarta.validation.Valid;
import kr.co.isajjim.domains.payment.application.request.PaymentConfirmRequest;
import kr.co.isajjim.domains.payment.application.response.PaymentReadyResponse;
import kr.co.isajjim.domains.payment.application.usecase.MovingPaymentUseCase;
import kr.co.isajjim.domains.payment.presentation.api.MovingPaymentApi;
import kr.co.isajjim.global.common.ApiResponse;
import kr.co.isajjim.global.common.ResponseCode;
import kr.co.isajjim.global.security.auth.CustomUserDetails;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/quote-requests/{quoteRequestId}/payments")
@RequiredArgsConstructor
public class MovingPaymentController implements MovingPaymentApi {

    private final MovingPaymentUseCase movingPaymentUseCase;

    @Override
    @PostMapping
    public ResponseEntity<ApiResponse<PaymentReadyResponse>> ready(
            @PathVariable Long quoteRequestId,
            @AuthenticationPrincipal CustomUserDetails user
    ) {
        PaymentReadyResponse response = movingPaymentUseCase.ready(quoteRequestId, user.getUserId());
        return ResponseEntity.ok(ApiResponse.ofSuccess(ResponseCode.OK, response));
    }

    @Override
    @PostMapping("/confirm")
    public ResponseEntity<ApiResponse<Void>> confirm(
            @PathVariable Long quoteRequestId,
            @RequestBody @Valid PaymentConfirmRequest request,
            @AuthenticationPrincipal CustomUserDetails user
    ) {
        movingPaymentUseCase.confirm(quoteRequestId, user.getUserId(), request);
        return ResponseEntity.ok(ApiResponse.ofSuccess(ResponseCode.OK));
    }
}
