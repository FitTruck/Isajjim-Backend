package kr.co.isajjim.domains.payment.presentation.controller;

import jakarta.validation.Valid;
import kr.co.isajjim.domains.payment.application.request.SettlementAccountRequest;
import kr.co.isajjim.domains.payment.application.response.SettlementAccountResponse;
import kr.co.isajjim.domains.payment.application.response.SettlementResponse;
import kr.co.isajjim.domains.payment.application.usecase.SettlementUseCase;
import kr.co.isajjim.domains.payment.domain.constant.SettlementStatus;
import kr.co.isajjim.domains.payment.presentation.api.PartnerSettlementApi;
import kr.co.isajjim.global.common.ApiResponse;
import kr.co.isajjim.global.common.ResponseCode;
import kr.co.isajjim.global.security.auth.CustomUserDetails;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/partner")
@RequiredArgsConstructor
public class PartnerSettlementController implements PartnerSettlementApi {

    private final SettlementUseCase settlementUseCase;

    @Override
    @GetMapping("/settlements")
    public ResponseEntity<ApiResponse<Page<SettlementResponse>>> getSettlements(
            @RequestParam(required = false) SettlementStatus status,
            Pageable pageable,
            @AuthenticationPrincipal CustomUserDetails user
    ) {
        Page<SettlementResponse> response = settlementUseCase.getList(user.getUserId(), status, pageable);
        return ResponseEntity.ok(ApiResponse.ofSuccess(ResponseCode.OK, response));
    }

    @Override
    @GetMapping("/settlement-account")
    public ResponseEntity<ApiResponse<SettlementAccountResponse>> getAccount(
            @AuthenticationPrincipal CustomUserDetails user
    ) {
        SettlementAccountResponse response = settlementUseCase.getAccount(user.getUserId());
        return ResponseEntity.ok(ApiResponse.ofSuccess(ResponseCode.OK, response));
    }

    @Override
    @PutMapping("/settlement-account")
    public ResponseEntity<ApiResponse<SettlementAccountResponse>> updateAccount(
            @RequestBody @Valid SettlementAccountRequest request,
            @AuthenticationPrincipal CustomUserDetails user
    ) {
        SettlementAccountResponse response = settlementUseCase.updateAccount(user.getUserId(), request);
        return ResponseEntity.ok(ApiResponse.ofSuccess(ResponseCode.OK, response));
    }
}
