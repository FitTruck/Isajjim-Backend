package kr.co.isajjim.domains.quote.presentation.controller;

import jakarta.validation.Valid;
import kr.co.isajjim.domains.quote.application.request.QuoteCancelRequest;
import kr.co.isajjim.domains.quote.application.response.QuoteIssueResponse;
import kr.co.isajjim.domains.quote.application.usecase.AdminQuoteUseCase;
import kr.co.isajjim.domains.quote.presentation.api.AdminQuoteApi;
import kr.co.isajjim.global.common.ApiResponse;
import kr.co.isajjim.global.common.ResponseCode;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/admin/quote-requests")
@RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN')")
public class AdminQuoteController implements AdminQuoteApi {

    private final AdminQuoteUseCase adminQuoteUseCase;

    @Override
    @GetMapping("/issues")
    public ResponseEntity<ApiResponse<Page<QuoteIssueResponse>>> getIssues(
            Pageable pageable
    ) {
        return ResponseEntity.ok(ApiResponse.ofSuccess(ResponseCode.OK, adminQuoteUseCase.getIssues(pageable)));
    }

    @Override
    @PostMapping("/{quoteRequestId}/complete")
    public ResponseEntity<ApiResponse<Void>> completeMoving(
            @PathVariable Long quoteRequestId
    ) {
        adminQuoteUseCase.complete(quoteRequestId);
        return ResponseEntity.ok(ApiResponse.ofSuccess(ResponseCode.OK));
    }

    @Override
    @PostMapping("/{quoteRequestId}/cancel")
    public ResponseEntity<ApiResponse<Void>> cancelReservation(
            @PathVariable Long quoteRequestId,
            @RequestBody @Valid QuoteCancelRequest request
    ) {
        adminQuoteUseCase.cancel(quoteRequestId, request.reason());
        return ResponseEntity.ok(ApiResponse.ofSuccess(ResponseCode.OK));
    }
}
