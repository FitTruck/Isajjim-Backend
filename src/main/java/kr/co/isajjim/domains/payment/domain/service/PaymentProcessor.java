package kr.co.isajjim.domains.payment.domain.service;

import kr.co.isajjim.domains.payment.persistence.entity.MovingPayment;
import kr.co.isajjim.domains.payment.persistence.entity.MovingRefund;
import kr.co.isajjim.global.common.ResponseCode;
import kr.co.isajjim.global.exception.BaseException;
import kr.co.isajjim.infra.toss.application.dto.TossPaymentResponse;
import kr.co.isajjim.infra.toss.domain.service.TossPaymentClient;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

// 토스를 호출하는 동안 DB 연결과 잠금을 잡지 않도록 트랜잭션 밖에서 실행한다.
@Slf4j
@Service
@RequiredArgsConstructor
public class PaymentProcessor {

    // 토스 인증은 길어도 30분이면 만료된다. 그 뒤에는 늦게 승인될 수 없다.
    private static final Duration APPROVAL_LIMIT = Duration.ofMinutes(40);

    private final MovingPaymentService movingPaymentService;
    private final TossPaymentClient tossPaymentClient;

    public void confirm(MovingPayment payment) {
        if (payment.isDone()) {
            return;
        }
        LocalDateTime approvedAt;
        try {
            approvedAt = tossPaymentClient.confirm(payment.getPaymentKey(), payment.getOrderId(), payment.getAmount());
        } catch (BaseException e) {
            // 응답만 놓쳤을 수 있으므로 실제 결과를 조회한다.
            if (!resolve(payment)) {
                throw e;
            }
            return;
        }
        movingPaymentService.complete(payment.getOrderId(), approvedAt);
    }

    // 응답을 놓쳤거나 서버가 멈춰 끝나지 않은 승인을 마무리한다.
    public void reconcile(MovingPayment payment, LocalDateTime now) {
        try {
            boolean resolved = resolve(payment);
            if (!resolved && payment.getConfirmStartedAt().plus(APPROVAL_LIMIT).isBefore(now)) {
                log.warn("승인되지 않은 채 만료된 결제를 실패 처리합니다. paymentId={}", payment.getId());
                movingPaymentService.fail(payment.getOrderId());
            }
        } catch (BaseException e) {
            if (e.getResponseCode() != ResponseCode.PAYMENT_FAILED) {
                throw e;
            }
        }
    }

    public void refund(Long refundId) {
        Optional<MovingRefund> found = movingPaymentService.findRefund(refundId).filter(MovingRefund::isPending);
        if (found.isEmpty()) {
            return;
        }
        MovingRefund refund = found.get();
        MovingPayment payment = refund.getPayment();
        List<MovingRefund> earlier = movingPaymentService.getRefunds(payment.getId()).stream()
                .filter(other -> other.getId() < refundId).toList();
        // 같은 결제의 환불은 순서대로 처리해야 토스의 잔액으로 처리 여부를 알 수 있다.
        if (earlier.stream().anyMatch(MovingRefund::isPending)) {
            return;
        }
        long before = payment.getAmount() - earlier.stream().mapToLong(MovingRefund::getAmount).sum();
        long after = before - refund.getAmount();
        TossPaymentResponse current = tossPaymentClient.find(payment.getPaymentKey())
                .filter(response -> response.matches(payment.getPaymentKey(), payment.getOrderId(), payment.getAmount()))
                .orElseThrow(() -> new BaseException(ResponseCode.TOSS_PAYMENT_CANCEL_FAILED));
        if (!Long.valueOf(after).equals(current.balanceAmount())) {
            if (!Long.valueOf(before).equals(current.balanceAmount())) {
                log.error("토스 잔액이 기록과 달라 환불을 멈춥니다. refundId={}", refundId);
                throw new BaseException(ResponseCode.TOSS_PAYMENT_CANCEL_FAILED);
            }
            tossPaymentClient.cancelPartially(payment.getPaymentKey(), payment.getOrderId(), payment.getAmount(),
                    refund.getAmount(), after, refund.getReason(), refundId);
        }
        movingPaymentService.completeRefund(refund);
    }

    // 승인 여부가 확정되면 true. 결제가 끝내 실패했으면 실패로 기록하고 예외를 던진다.
    private boolean resolve(MovingPayment payment) {
        Optional<TossPaymentResponse> found = tossPaymentClient.find(payment.getPaymentKey());
        if (found.isEmpty()) {
            return false;
        }
        TossPaymentResponse response = found.get();
        if (!response.matches(payment.getPaymentKey(), payment.getOrderId(), payment.getAmount())) {
            return false;
        }
        return switch (response.status()) {
            case "DONE" -> {
                movingPaymentService.complete(payment.getOrderId(), response.approvedTime());
                yield true;
            }
            case "ABORTED", "EXPIRED", "CANCELED" -> {
                movingPaymentService.fail(payment.getOrderId());
                throw new BaseException(ResponseCode.PAYMENT_FAILED);
            }
            default -> false;
        };
    }
}
