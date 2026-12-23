package kr.co.isajjim.domains.payment.persistence.entity;

import jakarta.persistence.*;
import kr.co.isajjim.domains.payment.domain.constant.MovingPaymentStatus;
import kr.co.isajjim.global.base.entity.BaseEntity;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

// 이사 비용 결제 한 건. 금액이 오르면 차액을 따로 결제하므로 예약 하나에 여러 건이 있을 수 있다.
@Entity
@Getter
@Table(name = "moving_payment",
        uniqueConstraints = @UniqueConstraint(name = "uk_moving_payment_order", columnNames = "order_id"),
        indexes = {
                @Index(name = "idx_moving_payment_request", columnList = "quote_request_id"),
                @Index(name = "idx_moving_payment_status", columnList = "status, confirm_started_at")
        })
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class MovingPayment extends BaseEntity {

    private static final long BASIS_POINTS = 10_000;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "moving_payment_id")
    private Long id;

    @Column(name = "quote_request_id", nullable = false)
    private Long quoteRequestId;

    @Column(name = "order_id", nullable = false, length = 64)
    private String orderId;

    @Column(nullable = false)
    private Long amount;

    // 결제를 시작한 시점의 수수료율(1 = 0.01%). 나중에 설정이 바뀌어도 이 결제에는 적용하지 않는다.
    @Column(nullable = false)
    private Integer feeRateBasisPoints;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private MovingPaymentStatus status;

    @Column(length = 200)
    private String paymentKey;

    @Column(name = "confirm_started_at")
    private LocalDateTime confirmStartedAt;

    private LocalDateTime approvedAt;

    // 환불하기로 한 금액의 합. 아직 처리 중인 환불도 포함한다.
    @Column(nullable = false)
    private Long refundAmount;

    public static MovingPayment ready(Long quoteRequestId, String orderId, long amount, int feeRateBasisPoints) {
        MovingPayment payment = new MovingPayment();
        payment.quoteRequestId = quoteRequestId;
        payment.orderId = orderId;
        payment.amount = amount;
        payment.feeRateBasisPoints = feeRateBasisPoints;
        payment.status = MovingPaymentStatus.READY;
        payment.refundAmount = 0L;
        return payment;
    }

    public void startConfirmation(String paymentKey) {
        this.paymentKey = paymentKey;
        this.confirmStartedAt = LocalDateTime.now();
        this.status = MovingPaymentStatus.CONFIRMING;
    }

    public void approve(LocalDateTime approvedAt) {
        this.approvedAt = approvedAt;
        this.status = MovingPaymentStatus.DONE;
    }

    public void fail() {
        this.status = MovingPaymentStatus.FAILED;
    }

    public void addRefund(long amount) {
        if (amount <= 0 || amount > paidAmount()) {
            throw new IllegalArgumentException("환불 금액이 결제 금액을 벗어났습니다.");
        }
        this.refundAmount += amount;
    }

    public boolean isConfirming() {
        return status == MovingPaymentStatus.CONFIRMING;
    }

    public boolean isDone() {
        return status == MovingPaymentStatus.DONE;
    }

    public long paidAmount() {
        return isDone() ? amount - refundAmount : 0;
    }

    // 1원 미만은 버린다.
    public long feeAmount() {
        return Math.multiplyExact(paidAmount(), feeRateBasisPoints.longValue()) / BASIS_POINTS;
    }
}
