package kr.co.isajjim.domains.payment.application.scheduler;

import kr.co.isajjim.domains.payment.domain.service.MovingPaymentService;
import kr.co.isajjim.domains.payment.domain.service.PaymentProcessor;
import kr.co.isajjim.domains.payment.persistence.entity.MovingPayment;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.concurrent.TimeUnit;

// 토스 응답을 놓친 결제와 끝나지 않은 환불을 마무리한다.
@Slf4j
@Component
@RequiredArgsConstructor
public class PaymentScheduler {

    private static final int MIN_AGE_MINUTES = 1;

    private final MovingPaymentService movingPaymentService;
    private final PaymentProcessor paymentProcessor;

    @Scheduled(initialDelay = 1, fixedDelay = 1, timeUnit = TimeUnit.MINUTES)
    public void reconcilePayments() {
        reconcilePayments(LocalDateTime.now());
    }

    public void reconcilePayments(LocalDateTime now) {
        for (MovingPayment payment : movingPaymentService.getConfirming()) {
            if (payment.getConfirmStartedAt().isAfter(now.minusMinutes(MIN_AGE_MINUTES))) {
                continue;
            }
            try {
                paymentProcessor.reconcile(payment, now);
            } catch (RuntimeException e) {
                log.error("결제 결과를 확인하지 못했습니다. paymentId={}, type={}",
                        payment.getId(), e.getClass().getSimpleName());
            }
        }
    }

    @Scheduled(initialDelay = 1, fixedDelay = 5, timeUnit = TimeUnit.MINUTES)
    public void retryRefunds() {
        for (Long refundId : movingPaymentService.getPendingRefundIds()) {
            try {
                paymentProcessor.refund(refundId);
            } catch (RuntimeException e) {
                log.error("환불하지 못했습니다. refundId={}, type={}", refundId, e.getClass().getSimpleName());
            }
        }
    }
}
