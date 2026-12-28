package kr.co.isajjim.domains.notification.application.listener;

import kr.co.isajjim.domains.notification.domain.constant.NotificationTarget;
import kr.co.isajjim.domains.notification.domain.service.NotificationService;
import kr.co.isajjim.domains.notification.persistence.entity.UserNotification;
import kr.co.isajjim.domains.quote.domain.event.QuoteNotificationEvent;
import kr.co.isajjim.domains.user.domain.event.PartnerApprovalDecidedEvent;
import lombok.RequiredArgsConstructor;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import java.util.List;

// 푸시와 달리 원래 작업과 같은 트랜잭션에서 저장해, 푸시를 받을 기기가 없거나 전송에 실패해도 목록에 남긴다.
@Component
@RequiredArgsConstructor
public class NotificationListener {

    private final NotificationService notificationService;

    @EventListener
    public void saveQuoteNotification(QuoteNotificationEvent event) {
        notificationService.createAll(event.recipientIds().stream()
                .map(recipientId -> UserNotification.builder()
                        .recipientId(recipientId)
                        .target(event.type().getTarget())
                        .type(event.type().name())
                        .title(event.type().getTitle())
                        .body(event.body())
                        .quoteRequestId(event.quoteRequestId())
                        .build())
                .toList());
    }

    // 업체 신청은 고객 앱에서 하므로 결과도 고객 앱에 보여준다.
    @EventListener
    public void savePartnerApproval(PartnerApprovalDecidedEvent event) {
        notificationService.createAll(List.of(UserNotification.builder()
                .recipientId(event.userId())
                .target(NotificationTarget.CUSTOMER)
                .type("PARTNER_" + event.approvalStatus().name())
                .title(PartnerApprovalDecidedEvent.TITLE)
                .body(event.body())
                .build()));
    }
}
