package kr.co.isajjim.domains.payment.domain.service;

import kr.co.isajjim.domains.payment.domain.constant.MovingPaymentStatus;
import kr.co.isajjim.domains.payment.domain.constant.RefundStatus;
import kr.co.isajjim.domains.payment.domain.event.RefundRequestedEvent;
import kr.co.isajjim.domains.payment.persistence.entity.MovingPayment;
import kr.co.isajjim.domains.payment.persistence.entity.MovingRefund;
import kr.co.isajjim.domains.payment.persistence.repository.MovingPaymentRepository;
import kr.co.isajjim.domains.payment.persistence.repository.MovingRefundRepository;
import kr.co.isajjim.domains.quote.domain.constant.PartnerQuoteStatus;
import kr.co.isajjim.domains.quote.domain.constant.QuoteNotificationType;
import kr.co.isajjim.domains.quote.domain.service.QuoteNotifier;
import kr.co.isajjim.domains.quote.persistence.entity.PartnerQuote;
import kr.co.isajjim.domains.quote.persistence.entity.QuoteRequest;
import kr.co.isajjim.domains.quote.persistence.repository.PartnerQuoteRepository;
import kr.co.isajjim.domains.quote.persistence.repository.QuoteRequestRepository;
import kr.co.isajjim.global.common.ResponseCode;
import kr.co.isajjim.global.exception.BaseException;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

// 모든 변경은 견적 요청을 먼저 잠그고 시작한다. 결제·취소·금액 변경·완료가 겹쳐도 차례로 처리된다.
@Service
@RequiredArgsConstructor
public class MovingPaymentService {

    private static final int BATCH_SIZE = 100;
    private static final int MAX_REASON_LENGTH = 200;

    private final MovingPaymentRepository movingPaymentRepository;
    private final MovingRefundRepository movingRefundRepository;
    private final QuoteRequestRepository quoteRequestRepository;
    private final PartnerQuoteRepository partnerQuoteRepository;
    private final FeePolicy feePolicy;
    private final QuoteNotifier quoteNotifier;
    private final ApplicationEventPublisher eventPublisher;

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public MovingPayment ready(Long quoteRequestId, Long customerId) {
        if (!feePolicy.isEnabled()) {
            throw new BaseException(ResponseCode.PAYMENT_NOT_AVAILABLE);
        }
        QuoteRequest request = lockRequest(quoteRequestId, customerId);
        List<MovingPayment> payments = movingPaymentRepository.findByQuoteRequestIdForUpdate(quoteRequestId);
        long unpaid = getPayableUnpaid(request, payments);
        String orderId = "moving_" + UUID.randomUUID().toString().replace("-", "");
        return movingPaymentRepository.save(
                MovingPayment.ready(quoteRequestId, orderId, unpaid, feePolicy.basisPoints()));
    }

    // 결제창이 열린 사이 금액이 바뀌었거나 다른 결제가 끝났으면 승인하지 않는다.
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public MovingPayment startConfirmation(Long quoteRequestId, Long customerId, String orderId,
                                           String paymentKey, long amount) {
        QuoteRequest request = lockRequest(quoteRequestId, customerId);
        List<MovingPayment> payments = movingPaymentRepository.findByQuoteRequestIdForUpdate(quoteRequestId);
        MovingPayment payment = find(payments, orderId);
        boolean sameAttempt = paymentKey.equals(payment.getPaymentKey());
        if (sameAttempt && (payment.isConfirming() || payment.isDone())) {
            return payment;
        }
        if (payment.getStatus() != MovingPaymentStatus.READY) {
            throw new BaseException(ResponseCode.PAYMENT_FAILED);
        }
        if (payment.getAmount() != amount || getPayableUnpaid(request, payments) != amount) {
            throw new BaseException(ResponseCode.PAYMENT_AMOUNT_CHANGED);
        }
        payment.startConfirmation(paymentKey);
        return payment;
    }

    // 승인을 기다리는 동안 예약이 취소됐거나 금액이 내렸으면 받은 돈을 바로 환불한다.
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void complete(String orderId, LocalDateTime approvedAt) {
        QuoteRequest request = lockRequest(getQuoteRequestId(orderId));
        List<MovingPayment> payments = movingPaymentRepository.findByQuoteRequestIdForUpdate(request.getId());
        MovingPayment payment = find(payments, orderId);
        if (payment.isDone()) {
            return;
        }
        payment.approve(approvedAt);
        request.clearPaymentDeadline();
        Optional<PartnerQuote> booked = findBooked(request);
        refundExcess(payments, booked.map(PartnerQuote::getPrice).orElse(0L), "예약이 취소되었거나 금액이 변경됨");
        booked.ifPresent(quote -> quoteNotifier.notify(quote.getPartnerId(), QuoteNotificationType.PAYMENT_COMPLETED,
                request, "고객이 이사 비용을 결제했습니다."));
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void fail(String orderId) {
        QuoteRequest request = lockRequest(getQuoteRequestId(orderId));
        MovingPayment payment = find(movingPaymentRepository.findByQuoteRequestIdForUpdate(request.getId()), orderId);
        if (payment.isConfirming()) {
            payment.fail();
        }
    }

    // 요청을 잠근 상태에서 호출한다. 내야 할 금액보다 더 받은 돈을 환불한다.
    public void refundExcess(Long quoteRequestId, long price, String reason) {
        refundExcess(movingPaymentRepository.findByQuoteRequestIdForUpdate(quoteRequestId), price, reason);
    }

    // 요청을 잠근 상태에서 호출한다. 이사를 완료해도 되는지 확인하고 결제 내역을 돌려준다.
    public List<MovingPayment> getPaidInFull(Long quoteRequestId, long price) {
        List<MovingPayment> payments = movingPaymentRepository.findByQuoteRequestIdForUpdate(quoteRequestId);
        if (payments.stream().anyMatch(MovingPayment::isConfirming)) {
            throw new BaseException(ResponseCode.PAYMENT_IN_PROGRESS);
        }
        long paid = sumPaid(payments);
        if ((feePolicy.isEnabled() || paid > 0) && paid != price) {
            throw new BaseException(ResponseCode.PAYMENT_REQUIRED);
        }
        return payments.stream().filter(payment -> payment.paidAmount() > 0).toList();
    }

    // 요청을 잠근 상태에서 호출한다.
    public boolean hasPaidOrConfirming(Long quoteRequestId) {
        return movingPaymentRepository.findByQuoteRequestIdForUpdate(quoteRequestId).stream()
                .anyMatch(payment -> payment.isConfirming() || payment.paidAmount() > 0);
    }

    public List<MovingPayment> getPayments(Collection<Long> quoteRequestIds) {
        return quoteRequestIds.isEmpty() ? List.of()
                : movingPaymentRepository.findByQuoteRequestIdIn(quoteRequestIds);
    }

    public List<MovingPayment> getConfirming() {
        return movingPaymentRepository.findByStatusOrderByConfirmStartedAt(
                MovingPaymentStatus.CONFIRMING, PageRequest.of(0, BATCH_SIZE));
    }

    public List<Long> getPendingRefundIds() {
        return movingRefundRepository.findIdsByStatus(RefundStatus.PENDING, PageRequest.of(0, BATCH_SIZE));
    }

    public Optional<MovingRefund> findRefund(Long refundId) {
        return movingRefundRepository.findWithPayment(refundId);
    }

    public List<MovingRefund> getRefunds(Long paymentId) {
        return movingRefundRepository.findByPayment_IdOrderById(paymentId);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void completeRefund(MovingRefund processed) {
        QuoteRequest request = lockRequest(processed.getPayment().getQuoteRequestId());
        MovingRefund refund = movingRefundRepository.findById(processed.getId()).orElseThrow();
        if (!refund.isPending()) {
            return;
        }
        refund.complete();
        quoteNotifier.notify(request.getCustomerId(), QuoteNotificationType.REFUND_COMPLETED, request,
                String.format("%,d원이 환불되었습니다.", refund.getAmount()));
    }

    // 최근 결제부터 환불한다. 실제 환불은 커밋한 뒤 RefundProcessor가 처리한다.
    private void refundExcess(List<MovingPayment> payments, long price, String reason) {
        long excess = sumPaid(payments) - price;
        List<MovingPayment> latestFirst = payments.stream()
                .sorted(Comparator.comparing(MovingPayment::getId).reversed()).toList();
        for (MovingPayment payment : latestFirst) {
            long amount = Math.min(excess, payment.paidAmount());
            if (amount > 0) {
                payment.addRefund(amount);
                MovingRefund refund = movingRefundRepository.save(MovingRefund.request(payment, amount,
                        reason.substring(0, Math.min(reason.length(), MAX_REASON_LENGTH))));
                eventPublisher.publishEvent(new RefundRequestedEvent(refund.getId()));
                excess -= amount;
            }
        }
    }

    private long getPayableUnpaid(QuoteRequest request, List<MovingPayment> payments) {
        if (!request.isReserved()) {
            throw new BaseException(ResponseCode.INVALID_QUOTE_STATUS);
        }
        if (payments.stream().anyMatch(MovingPayment::isConfirming)) {
            throw new BaseException(ResponseCode.PAYMENT_IN_PROGRESS);
        }
        long price = findBooked(request).map(PartnerQuote::getPrice)
                .orElseThrow(() -> new BaseException(ResponseCode.INVALID_QUOTE_STATUS));
        long unpaid = price - sumPaid(payments);
        if (unpaid <= 0) {
            throw new BaseException(ResponseCode.NOTHING_TO_PAY);
        }
        return unpaid;
    }

    private Optional<PartnerQuote> findBooked(QuoteRequest request) {
        return partnerQuoteRepository.findByQuoteRequest_IdOrderById(request.getId()).stream()
                .filter(quote -> quote.getStatus() == PartnerQuoteStatus.SELECTED
                        || quote.getStatus() == PartnerQuoteStatus.COMPLETED)
                .findFirst();
    }

    private Long getQuoteRequestId(String orderId) {
        return movingPaymentRepository.findQuoteRequestIdByOrderId(orderId)
                .orElseThrow(() -> new BaseException(ResponseCode.NOT_FOUND_PAYMENT));
    }

    private QuoteRequest lockRequest(Long quoteRequestId, Long customerId) {
        QuoteRequest request = lockRequest(quoteRequestId);
        if (!request.getCustomerId().equals(customerId)) {
            throw new BaseException(ResponseCode.NOT_FOUND_QUOTE_REQUEST);
        }
        return request;
    }

    private QuoteRequest lockRequest(Long quoteRequestId) {
        return quoteRequestRepository.findByIdForUpdate(quoteRequestId)
                .orElseThrow(() -> new BaseException(ResponseCode.NOT_FOUND_QUOTE_REQUEST));
    }

    private static MovingPayment find(List<MovingPayment> payments, String orderId) {
        return payments.stream().filter(payment -> payment.getOrderId().equals(orderId)).findFirst()
                .orElseThrow(() -> new BaseException(ResponseCode.NOT_FOUND_PAYMENT));
    }

    private static long sumPaid(List<MovingPayment> payments) {
        return payments.stream().mapToLong(MovingPayment::paidAmount).sum();
    }
}
