package kr.co.isajjim.domains.user.application.listener;

import kr.co.isajjim.domains.chat.domain.constant.PushCategory;
import kr.co.isajjim.domains.chat.domain.service.FcmNotificationService;
import kr.co.isajjim.domains.user.domain.event.PartnerApprovalDecidedEvent;
import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.util.Map;

@Component
@RequiredArgsConstructor
public class PartnerApprovalEventListener {

    private final FcmNotificationService fcmNotificationService;

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void handlePartnerApprovalDecided(PartnerApprovalDecidedEvent event) {
        fcmNotificationService.sendNotification(
                event.userId(),
                PartnerApprovalDecidedEvent.TITLE,
                event.body(),
                PushCategory.ESSENTIAL,
                Map.of("approvalStatus", event.approvalStatus().name())
        );
    }
}
