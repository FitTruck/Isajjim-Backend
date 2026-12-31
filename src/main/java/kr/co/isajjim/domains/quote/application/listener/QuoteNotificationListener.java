package kr.co.isajjim.domains.quote.application.listener;

import kr.co.isajjim.domains.chat.domain.service.FcmNotificationService;
import kr.co.isajjim.domains.quote.domain.event.QuoteNotificationEvent;
import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.util.Map;

@Component
@RequiredArgsConstructor
public class QuoteNotificationListener {

    private final FcmNotificationService fcmNotificationService;

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void handleQuoteNotification(QuoteNotificationEvent event) {
        Map<String, String> data = Map.of(
                "type", event.type().name(),
                "target", event.type().getTarget().name(),
                "quoteRequestId", String.valueOf(event.quoteRequestId()));
        event.recipientIds().forEach(recipientId ->
                fcmNotificationService.sendNotification(recipientId, event.type().getTitle(), event.body(),
                        event.type().getCategory(), data));
    }
}
