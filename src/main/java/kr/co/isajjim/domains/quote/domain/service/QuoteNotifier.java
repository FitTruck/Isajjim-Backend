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
        notify(List.of(recipientId), type, request, body);
    }

    public void notify(List<Long> recipientIds, QuoteNotificationType type, QuoteRequest request, String body) {
        if (!recipientIds.isEmpty()) {
            eventPublisher.publishEvent(new QuoteNotificationEvent(recipientIds, type, request.getId(), body));
        }
    }
}
