package kr.co.isajjim.domains.quote;

import kr.co.isajjim.domains.chat.domain.constant.PushCategory;
import kr.co.isajjim.domains.chat.domain.service.FcmNotificationService;
import kr.co.isajjim.domains.quote.application.listener.QuoteNotificationListener;
import kr.co.isajjim.domains.quote.domain.constant.QuoteNotificationType;
import kr.co.isajjim.domains.quote.domain.event.QuoteNotificationEvent;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;

class QuoteNotificationListenerTest {

    @DisplayName("받는 사람마다 앱을 구분하는 값과 견적 요청 ID를 담아 푸시를 보낸다.")
    @Test
    void sendsPushToEachRecipient() {
        FcmNotificationService fcm = mock(FcmNotificationService.class);
        new QuoteNotificationListener(fcm).handleQuoteNotification(new QuoteNotificationEvent(
                List.of(1L, 2L), QuoteNotificationType.REQUEST_RECEIVED, 7L, "본문"));

        Map<String, String> data = Map.of("type", "REQUEST_RECEIVED", "target", "PARTNER", "quoteRequestId", "7");
        verify(fcm).sendNotification(1L, "새 견적 요청", "본문", PushCategory.ESTIMATE, data);
        verify(fcm).sendNotification(2L, "새 견적 요청", "본문", PushCategory.ESTIMATE, data);
        verifyNoMoreInteractions(fcm);
    }

    @DisplayName("견적 도착과 금액 변경 요청은 '새로운 견적'으로, 나머지는 '견적 요청 현황'으로 구분한다.")
    @Test
    void onlyOffersUseOfferCategory() {
        assertThat(QuoteNotificationType.values())
                .filteredOn(type -> type.getCategory() == PushCategory.OFFER)
                .containsExactly(QuoteNotificationType.QUOTE_SENT, QuoteNotificationType.PRICE_CHANGE_PROPOSED);
        assertThat(QuoteNotificationType.values())
                .filteredOn(type -> type.getCategory() != PushCategory.OFFER)
                .allMatch(type -> type.getCategory() == PushCategory.ESTIMATE);
    }
}
