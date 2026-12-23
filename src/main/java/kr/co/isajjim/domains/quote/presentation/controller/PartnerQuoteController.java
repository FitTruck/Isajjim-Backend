package kr.co.isajjim.domains.quote.presentation.controller;

import jakarta.validation.Valid;
import kr.co.isajjim.domains.quote.application.request.PartnerQuoteSendRequest;
import kr.co.isajjim.domains.quote.application.request.PriceChangeRequest;
import kr.co.isajjim.domains.quote.application.request.QuoteCancelRequest;
import kr.co.isajjim.domains.quote.application.response.PartnerQuoteRequestDetailResponse;
import kr.co.isajjim.domains.quote.application.response.PartnerQuoteRequestResponse;
import kr.co.isajjim.domains.quote.application.usecase.PartnerQuoteUseCase;
import kr.co.isajjim.domains.quote.domain.constant.PartnerQuoteStatus;
import kr.co.isajjim.domains.quote.presentation.api.PartnerQuoteApi;
import kr.co.isajjim.global.common.ApiResponse;
import kr.co.isajjim.global.common.ResponseCode;
import kr.co.isajjim.global.security.auth.CustomUserDetails;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/v1/partner")
@RequiredArgsConstructor
public class PartnerQuoteController implements PartnerQuoteApi {

    private final PartnerQuoteUseCase partnerQuoteUseCase;

    @Override
    @GetMapping("/quote-requests")
    public ResponseEntity<ApiResponse<Page<PartnerQuoteRequestResponse>>> getQuoteRequests(
            @RequestParam(required = false) PartnerQuoteStatus status,
            Pageable pageable,
            @AuthenticationPrincipal CustomUserDetails user
    ) {
        Page<PartnerQuoteRequestResponse> response = partnerQuoteUseCase.getList(user.getUserId(), status, pageable);
        return ResponseEntity.ok(ApiResponse.ofSuccess(ResponseCode.OK, response));
    }

    @Override
    @GetMapping("/schedule")
    public ResponseEntity<ApiResponse<List<PartnerQuoteRequestResponse>>> getSchedule(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @AuthenticationPrincipal CustomUserDetails user
    ) {
        List<PartnerQuoteRequestResponse> response = partnerQuoteUseCase.getSchedule(user.getUserId(), from, to);
        return ResponseEntity.ok(ApiResponse.ofSuccess(ResponseCode.OK, response));
    }

    @Override
    @GetMapping("/quote-requests/{quoteRequestId}")
    public ResponseEntity<ApiResponse<PartnerQuoteRequestDetailResponse>> getQuoteRequest(
            @PathVariable Long quoteRequestId,
            @AuthenticationPrincipal CustomUserDetails user
    ) {
        PartnerQuoteRequestDetailResponse response = partnerQuoteUseCase.get(quoteRequestId, user.getUserId());
        return ResponseEntity.ok(ApiResponse.ofSuccess(ResponseCode.OK, response));
    }

    @Override
    @PutMapping("/quote-requests/{quoteRequestId}/quote")
    public ResponseEntity<ApiResponse<PartnerQuoteRequestResponse>> sendQuote(
            @PathVariable Long quoteRequestId,
            @RequestBody @Valid PartnerQuoteSendRequest request,
            @AuthenticationPrincipal CustomUserDetails user
    ) {
        PartnerQuoteRequestResponse response = partnerQuoteUseCase.send(quoteRequestId, user.getUserId(), request);
        return ResponseEntity.ok(ApiResponse.ofSuccess(ResponseCode.OK, response));
    }

    @Override
    @DeleteMapping("/quote-requests/{quoteRequestId}/quote")
    public ResponseEntity<ApiResponse<PartnerQuoteRequestResponse>> withdrawQuote(
            @PathVariable Long quoteRequestId,
            @AuthenticationPrincipal CustomUserDetails user
    ) {
        PartnerQuoteRequestResponse response = partnerQuoteUseCase.withdraw(quoteRequestId, user.getUserId());
        return ResponseEntity.ok(ApiResponse.ofSuccess(ResponseCode.OK, response));
    }

    @Override
    @PostMapping("/quote-requests/{quoteRequestId}/decline")
    public ResponseEntity<ApiResponse<PartnerQuoteRequestResponse>> declineQuoteRequest(
            @PathVariable Long quoteRequestId,
            @AuthenticationPrincipal CustomUserDetails user
    ) {
        PartnerQuoteRequestResponse response = partnerQuoteUseCase.decline(quoteRequestId, user.getUserId());
        return ResponseEntity.ok(ApiResponse.ofSuccess(ResponseCode.OK, response));
    }

    @Override
    @PutMapping("/quote-requests/{quoteRequestId}/price-change")
    public ResponseEntity<ApiResponse<PartnerQuoteRequestResponse>> proposePriceChange(
            @PathVariable Long quoteRequestId,
            @RequestBody @Valid PriceChangeRequest request,
            @AuthenticationPrincipal CustomUserDetails user
    ) {
        PartnerQuoteRequestResponse response = partnerQuoteUseCase.proposePrice(quoteRequestId, user.getUserId(), request);
        return ResponseEntity.ok(ApiResponse.ofSuccess(ResponseCode.OK, response));
    }

    @Override
    @PostMapping("/quote-requests/{quoteRequestId}/cancel")
    public ResponseEntity<ApiResponse<PartnerQuoteRequestResponse>> cancelReservation(
            @PathVariable Long quoteRequestId,
            @RequestBody @Valid QuoteCancelRequest request,
            @AuthenticationPrincipal CustomUserDetails user
    ) {
        PartnerQuoteRequestResponse response = partnerQuoteUseCase.cancelReservation(quoteRequestId, user.getUserId(), request);
        return ResponseEntity.ok(ApiResponse.ofSuccess(ResponseCode.OK, response));
    }

    @Override
    @PostMapping("/quote-requests/{quoteRequestId}/completion-request")
    public ResponseEntity<ApiResponse<Void>> requestCompletion(
            @PathVariable Long quoteRequestId,
            @AuthenticationPrincipal CustomUserDetails user
    ) {
        partnerQuoteUseCase.requestCompletion(quoteRequestId, user.getUserId());
        return ResponseEntity.ok(ApiResponse.ofSuccess(ResponseCode.OK));
    }
}
