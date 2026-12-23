package kr.co.isajjim.domains.payment.application.listener;

import kr.co.isajjim.domains.payment.domain.event.RefundRequestedEvent;
import kr.co.isajjim.domains.payment.domain.service.PaymentProcessor;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

@Slf4j
@Component
@RequiredArgsConstructor
public class RefundEventListener {

    private final PaymentProcessor paymentProcessor;

    // 실패하면 PaymentScheduler가 다시 시도한다.
    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void handleRefundRequested(RefundRequestedEvent event) {
        try {
            paymentProcessor.refund(event.refundId());
        } catch (RuntimeException e) {
            log.warn("환불하지 못해 나중에 다시 시도합니다. refundId={}, type={}",
                    event.refundId(), e.getClass().getSimpleName());
        }
    }
}
