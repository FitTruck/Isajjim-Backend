package kr.co.isajjim.domains.payment.presentation.controller;

import kr.co.isajjim.domains.payment.application.response.AdminSettlementResponse;
import kr.co.isajjim.domains.payment.application.usecase.SettlementUseCase;
import kr.co.isajjim.domains.payment.domain.constant.SettlementStatus;
import kr.co.isajjim.domains.payment.presentation.api.AdminSettlementApi;
import kr.co.isajjim.global.common.ApiResponse;
import kr.co.isajjim.global.common.ResponseCode;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/admin/settlements")
@RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN')")
public class AdminSettlementController implements AdminSettlementApi {

    private final SettlementUseCase settlementUseCase;

    @Override
    @GetMapping
    public ResponseEntity<ApiResponse<Page<AdminSettlementResponse>>> getSettlements(
            @RequestParam(required = false) SettlementStatus status,
            Pageable pageable
    ) {
        Page<AdminSettlementResponse> response = settlementUseCase.getAll(status, pageable);
        return ResponseEntity.ok(ApiResponse.ofSuccess(ResponseCode.OK, response));
    }

    @Override
    @PostMapping("/{settlementId}/paid")
    public ResponseEntity<ApiResponse<AdminSettlementResponse>> markPaid(
            @PathVariable Long settlementId
    ) {
        AdminSettlementResponse response = settlementUseCase.payOut(settlementId);
        return ResponseEntity.ok(ApiResponse.ofSuccess(ResponseCode.OK, response));
    }
}
