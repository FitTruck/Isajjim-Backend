package kr.co.isajjim.domains.quote.domain.event;

import kr.co.isajjim.domains.quote.domain.constant.QuoteNotificationType;

import java.util.List;

public record QuoteNotificationEvent(
        List<Long> recipientIds,
        QuoteNotificationType type,
        Long quoteRequestId,
        String body
) {
}
