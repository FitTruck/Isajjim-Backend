package kr.co.isajjim.domains.quote.domain.service;

import kr.co.isajjim.domains.quote.domain.constant.QuoteNotificationType;
import kr.co.isajjim.domains.quote.domain.event.QuoteNotificationEvent;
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

    public void notify(List<Long> recipientIds, QuoteNotificationType type, QuoteRequest request, String body) {
        if (!recipientIds.isEmpty()) {
            eventPublisher.publishEvent(new QuoteNotificationEvent(recipientIds, type, request.getId(), body));
        }
    }
}
