package kr.co.isajjim.domains.quote.application.usecase;

import kr.co.isajjim.domains.quote.application.response.QuoteIssueResponse;
import kr.co.isajjim.domains.quote.domain.constant.CanceledBy;
import kr.co.isajjim.domains.quote.domain.constant.QuoteNotificationType;
import kr.co.isajjim.domains.quote.domain.service.QuoteNotifier;
import kr.co.isajjim.domains.quote.domain.service.QuoteService;
import kr.co.isajjim.domains.quote.persistence.entity.PartnerQuote;
import kr.co.isajjim.domains.quote.persistence.entity.QuoteRequest;
import kr.co.isajjim.global.annotation.UseCase;
import kr.co.isajjim.global.common.ResponseCode;
import kr.co.isajjim.global.exception.BaseException;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

// 고객이 완료를 누르지 않거나 업체가 오지 않은 예약을 관리자가 확인하고 마무리한다.
@UseCase
@RequiredArgsConstructor
@Transactional
public class AdminQuoteUseCase {

    private final QuoteService quoteService;
    private final QuoteNotifier quoteNotifier;

    @Transactional(readOnly = true)
    public Page<QuoteIssueResponse> getIssues(Pageable pageable) {
        return quoteService.getOpenIssues(pageable).map(QuoteIssueResponse::from);
    }

    public void complete(Long quoteRequestId) {
        QuoteRequest request = quoteService.getForUpdate(quoteRequestId);
        PartnerQuote completed = quoteService.completeMoving(request, quoteService.getQuotes(quoteRequestId));
        quoteNotifier.notify(completed.getPartnerId(), QuoteNotificationType.MOVING_COMPLETED, request,
                "관리자가 이사 완료를 확인했습니다.");
    }

    public void cancel(Long quoteRequestId, String reason) {
        QuoteRequest request = quoteService.getForUpdate(quoteRequestId);
        if (!request.isReserved()) {
            throw new BaseException(ResponseCode.INVALID_QUOTE_STATUS);
        }
        List<Long> partnerIds = quoteService.cancelRequest(
                request, quoteService.getQuotes(quoteRequestId), CanceledBy.ADMIN, reason);
        partnerIds.forEach(partnerId -> quoteNotifier.notify(partnerId, QuoteNotificationType.CANCELED_BY_CUSTOMER, request,
                "관리자가 이사 예약을 취소했습니다."));
        quoteNotifier.notify(request.getCustomerId(), QuoteNotificationType.CANCELED_BY_PARTNER, request,
                "관리자가 이사 예약을 취소했습니다.");
    }
}
