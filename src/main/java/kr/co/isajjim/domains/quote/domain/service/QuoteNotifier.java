package kr.co.isajjim.domains.quote.domain.service;

import kr.co.isajjim.domains.quote.domain.constant.QuoteNotificationType;
import kr.co.isajjim.domains.quote.domain.event.QuoteNotificationEvent;
import kr.co.isajjim.domains.quote.persistence.entity.PartnerQuote;
import kr.co.isajjim.domains.quote.persistence.entity.QuoteRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
@RequiredArgsConstructor
public class QuoteNotifier {

    private final ApplicationEventPublisher eventPublisher;

    public void notify(Long recipientId, QuoteNotificationType type, QuoteRequest request, String body) {
        notify(recipientId, type, request.getId(), body);
    }

    public void notify(Long recipientId, QuoteNotificationType type, Long quoteRequestId, String body) {
        eventPublisher.publishEvent(new QuoteNotificationEvent(List.of(recipientId), type, quoteRequestId, body));
    }

    public void notifyWithdrawn(PartnerQuote quote) {
        QuoteRequest request = quote.getQuoteRequest();
        notify(request.getCustomerId(), QuoteNotificationType.QUOTE_WITHDRAWN, request,
                quote.getCompanyName() + "에서 견적을 거두었습니다.");
    }

    public void notifyUnavailable(PartnerQuote quote) {
        QuoteRequest request = quote.getQuoteRequest();
        notify(request.getCustomerId(), QuoteNotificationType.QUOTE_UNAVAILABLE, request,
                quote.getCompanyName() + "에서 그날 이사할 수 없게 되었습니다. 다른 견적을 확인해주세요.");
    }

    public void notify(List<Long> recipientIds, QuoteNotificationType type, QuoteRequest request, String body) {
        if (!recipientIds.isEmpty()) {
            eventPublisher.publishEvent(new QuoteNotificationEvent(recipientIds, type, request.getId(), body));
        }
    }
}
