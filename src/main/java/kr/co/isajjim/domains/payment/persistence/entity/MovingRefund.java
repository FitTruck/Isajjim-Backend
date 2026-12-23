package kr.co.isajjim.domains.payment.persistence.entity;

import jakarta.persistence.*;
import kr.co.isajjim.domains.payment.domain.constant.RefundStatus;
import kr.co.isajjim.global.base.entity.BaseEntity;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Entity
@Getter
@Table(name = "moving_refund",
        indexes = {
                @Index(name = "idx_moving_refund_payment", columnList = "moving_payment_id"),
                @Index(name = "idx_moving_refund_status", columnList = "status")
        })
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class MovingRefund extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "moving_refund_id")
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "moving_payment_id", nullable = false)
    private MovingPayment payment;

    @Column(nullable = false)
    private Long amount;

    @Column(nullable = false, length = 200)
    private String reason;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private RefundStatus status;

    private LocalDateTime refundedAt;

    public static MovingRefund request(MovingPayment payment, long amount, String reason) {
        MovingRefund refund = new MovingRefund();
        refund.payment = payment;
        refund.amount = amount;
        refund.reason = reason;
        refund.status = RefundStatus.PENDING;
        return refund;
    }

    public void complete() {
        this.status = RefundStatus.DONE;
        this.refundedAt = LocalDateTime.now();
    }

    public boolean isPending() {
        return status == RefundStatus.PENDING;
    }
}
