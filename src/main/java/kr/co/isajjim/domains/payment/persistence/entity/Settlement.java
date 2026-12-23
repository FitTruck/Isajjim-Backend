package kr.co.isajjim.domains.payment.persistence.entity;

import jakarta.persistence.*;
import kr.co.isajjim.domains.payment.domain.constant.SettlementStatus;
import kr.co.isajjim.global.base.entity.BaseEntity;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.LocalDate;
import java.time.LocalDateTime;

// 완료된 이사 한 건에 대해 업체에 줄 돈
@Entity
@Getter
@Table(name = "settlement",
        uniqueConstraints = @UniqueConstraint(name = "uk_settlement_request", columnNames = "quote_request_id"),
        indexes = {
                @Index(name = "idx_settlement_partner", columnList = "partner_id, status"),
                @Index(name = "idx_settlement_status", columnList = "status, due_date")
        })
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Settlement extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "settlement_id")
    private Long id;

    @Column(name = "quote_request_id", nullable = false)
    private Long quoteRequestId;

    @Column(name = "partner_id", nullable = false)
    private Long partnerId;

    private String companyName;

    @Column(nullable = false)
    private Long paidAmount;

    @Column(nullable = false)
    private Long feeAmount;

    @Column(nullable = false)
    private Long payoutAmount;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private SettlementStatus status;

    @Column(name = "due_date", nullable = false)
    private LocalDate dueDate;

    private LocalDateTime paidOutAt;

    public static Settlement create(Long quoteRequestId, Long partnerId, String companyName,
                                    long paidAmount, long feeAmount, LocalDate dueDate) {
        Settlement settlement = new Settlement();
        settlement.quoteRequestId = quoteRequestId;
        settlement.partnerId = partnerId;
        settlement.companyName = companyName;
        settlement.paidAmount = paidAmount;
        settlement.feeAmount = feeAmount;
        settlement.payoutAmount = paidAmount - feeAmount;
        settlement.status = SettlementStatus.PENDING;
        settlement.dueDate = dueDate;
        return settlement;
    }

    public void payOut() {
        this.status = SettlementStatus.PAID;
        this.paidOutAt = LocalDateTime.now();
    }

    public boolean isPending() {
        return status == SettlementStatus.PENDING;
    }
}
