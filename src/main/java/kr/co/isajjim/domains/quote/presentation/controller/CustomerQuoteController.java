package kr.co.isajjim.domains.quote.presentation.controller;

import jakarta.validation.Valid;
import kr.co.isajjim.domains.quote.application.request.CustomerQuoteCancelRequest;
import kr.co.isajjim.domains.quote.application.request.PriceChangeAnswerRequest;
import kr.co.isajjim.domains.quote.application.request.QuoteIssueRequest;
import kr.co.isajjim.domains.quote.application.request.QuoteSelectRequest;
import kr.co.isajjim.domains.quote.application.response.QuoteRequestResponse;
import kr.co.isajjim.domains.quote.application.usecase.CustomerQuoteUseCase;
import kr.co.isajjim.domains.quote.presentation.api.CustomerQuoteApi;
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
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class CustomerQuoteController implements CustomerQuoteApi {

    private final CustomerQuoteUseCase customerQuoteUseCase;

    @Override
    @PostMapping("/estimates/{estimateId}/quote-requests")
    public ResponseEntity<ApiResponse<QuoteRequestResponse>> createQuoteRequest(
            @PathVariable Long estimateId,
            @AuthenticationPrincipal CustomUserDetails user
    ) {
        QuoteRequestResponse response = customerQuoteUseCase.create(estimateId, user.getUserId());
        return ResponseEntity.ok(ApiResponse.ofSuccess(ResponseCode.OK, response));
    }

    @Override
    @GetMapping("/quote-requests")
    public ResponseEntity<ApiResponse<Page<QuoteRequestResponse>>> getQuoteRequests(
            @RequestParam(required = false) Long estimateId,
            Pageable pageable,
            @AuthenticationPrincipal CustomUserDetails user
    ) {
        Page<QuoteRequestResponse> response = customerQuoteUseCase.getList(user.getUserId(), estimateId, pageable);
        return ResponseEntity.ok(ApiResponse.ofSuccess(ResponseCode.OK, response));
    }

    @Override
    @GetMapping("/quote-requests/{quoteRequestId}")
    public ResponseEntity<ApiResponse<QuoteRequestResponse>> getQuoteRequest(
            @PathVariable Long quoteRequestId,
            @AuthenticationPrincipal CustomUserDetails user
    ) {
        QuoteRequestResponse response = customerQuoteUseCase.get(quoteRequestId, user.getUserId());
        return ResponseEntity.ok(ApiResponse.ofSuccess(ResponseCode.OK, response));
    }

    @Override
    @PostMapping("/quote-requests/{quoteRequestId}/select")
    public ResponseEntity<ApiResponse<QuoteRequestResponse>> selectQuote(
            @PathVariable Long quoteRequestId,
            @RequestBody @Valid QuoteSelectRequest request,
            @AuthenticationPrincipal CustomUserDetails user
    ) {
        QuoteRequestResponse response = customerQuoteUseCase.select(quoteRequestId, user.getUserId(), request);
        return ResponseEntity.ok(ApiResponse.ofSuccess(ResponseCode.OK, response));
    }

    @Override
    @PostMapping("/quote-requests/{quoteRequestId}/price-change/answer")
    public ResponseEntity<ApiResponse<QuoteRequestResponse>> answerPriceChange(
            @PathVariable Long quoteRequestId,
            @RequestBody @Valid PriceChangeAnswerRequest request,
            @AuthenticationPrincipal CustomUserDetails user
    ) {
        QuoteRequestResponse response = customerQuoteUseCase.answerPriceChange(quoteRequestId, user.getUserId(), request);
        return ResponseEntity.ok(ApiResponse.ofSuccess(ResponseCode.OK, response));
    }

    @Override
    @PostMapping("/quote-requests/{quoteRequestId}/cancel")
    public ResponseEntity<ApiResponse<QuoteRequestResponse>> cancelQuoteRequest(
            @PathVariable Long quoteRequestId,
            @RequestBody @Valid CustomerQuoteCancelRequest request,
            @AuthenticationPrincipal CustomUserDetails user
    ) {
        QuoteRequestResponse response = customerQuoteUseCase.cancel(quoteRequestId, user.getUserId(), request);
        return ResponseEntity.ok(ApiResponse.ofSuccess(ResponseCode.OK, response));
    }

    @Override
    @PostMapping("/quote-requests/{quoteRequestId}/complete")
    public ResponseEntity<ApiResponse<QuoteRequestResponse>> completeMoving(
            @PathVariable Long quoteRequestId,
            @AuthenticationPrincipal CustomUserDetails user
    ) {
        QuoteRequestResponse response = customerQuoteUseCase.complete(quoteRequestId, user.getUserId());
        return ResponseEntity.ok(ApiResponse.ofSuccess(ResponseCode.OK, response));
    }

    @Override
    @PostMapping("/quote-requests/{quoteRequestId}/issue")
    public ResponseEntity<ApiResponse<QuoteRequestResponse>> reportIssue(
            @PathVariable Long quoteRequestId,
            @RequestBody @Valid QuoteIssueRequest request,
            @AuthenticationPrincipal CustomUserDetails user
    ) {
        QuoteRequestResponse response = customerQuoteUseCase.reportIssue(quoteRequestId, user.getUserId(), request);
        return ResponseEntity.ok(ApiResponse.ofSuccess(ResponseCode.OK, response));
    }
}
