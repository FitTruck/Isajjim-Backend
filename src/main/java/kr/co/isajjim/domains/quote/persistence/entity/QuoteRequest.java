package kr.co.isajjim.domains.quote.persistence.entity;

import jakarta.persistence.*;
import kr.co.isajjim.domains.quote.domain.constant.CanceledBy;
import kr.co.isajjim.domains.quote.domain.constant.QuoteRequestStatus;
import kr.co.isajjim.domains.user.domain.constant.MovingScale;
import kr.co.isajjim.global.base.entity.BaseEntity;
import lombok.*;

import java.time.LocalDate;
import java.time.LocalDateTime;

// 고객이 탈퇴해 견적서가 지워져도 거래 기록은 남도록 사용자와 견적서를 FK 없이 ID로 참조한다.
@Entity
@Getter
@Table(name = "quote_request", indexes = {
        @Index(name = "idx_quote_request_estimate", columnList = "estimate_id"),
        @Index(name = "idx_quote_request_customer", columnList = "customer_id, created_date"),
        @Index(name = "idx_quote_request_moving_date", columnList = "moving_date"),
        @Index(name = "idx_quote_request_payment_due", columnList = "status, payment_due_at"),
        @Index(name = "idx_quote_request_completion", columnList = "status, completion_requested_at")
})
@Builder
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor(access = AccessLevel.PRIVATE)
public class QuoteRequest extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "quote_request_id")
    private Long id;

    @Column(nullable = false)
    private Long estimateId;

    @Column(nullable = false)
    private Long customerId;

    @Builder.Default
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private QuoteRequestStatus status = QuoteRequestStatus.OPEN;

    @Column(nullable = false)
    private LocalDate movingDate;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private MovingScale movingScale;

    // 번지 없이 동·도로명까지만 저장한다.
    @Column(nullable = false)
    private String startArea;

    @Column(nullable = false)
    private String endArea;

    // 필요한 트럭의 적재량 합. 트럭 수를 모르면 0.
    @Column(nullable = false)
    private int requiredCapacityKg;

    // 업체가 견적을 보낼 수 있는 기한
    @Column(nullable = false)
    private LocalDateTime expiresAt;

    // 첫 결제를 마쳐야 하는 기한. 앱 결제가 꺼져 있거나 결제를 마쳤으면 없다.
    private LocalDateTime paymentDueAt;

    private LocalDateTime paymentRemindedAt;

    // 업체가 이사 완료 확인을 처음 요청한 시각
    private LocalDateTime completionRequestedAt;

    private LocalDateTime completionRemindedAt;

    private LocalDateTime issueReportedAt;

    @Column(length = 1000)
    private String issueDetail;

    private LocalDateTime completedAt;

    @Enumerated(EnumType.STRING)
    private CanceledBy canceledBy;

    @Column(length = 500)
    private String cancelReason;

    public boolean isOpen() {
        return status == QuoteRequestStatus.OPEN;
    }

    public boolean isReserved() {
        return status == QuoteRequestStatus.RESERVED;
    }

    public void reserve() {
        this.status = QuoteRequestStatus.RESERVED;
    }

    public void startPaymentDeadline(LocalDateTime dueAt) {
        this.paymentDueAt = dueAt;
    }

    public void clearPaymentDeadline() {
        this.paymentDueAt = null;
    }

    public void markPaymentReminded(LocalDateTime now) {
        this.paymentRemindedAt = now;
    }

    // 다시 요청해도 자동 완료가 미뤄지지 않도록 처음 시각을 유지한다.
    public void requestCompletion(LocalDateTime now) {
        if (completionRequestedAt == null) {
            this.completionRequestedAt = now;
            this.completionRemindedAt = now;
        }
    }

    public void markCompletionReminded(LocalDateTime now) {
        this.completionRemindedAt = now;
    }

    public void reportIssue(LocalDateTime now, String detail) {
        this.issueReportedAt = now;
        this.issueDetail = detail;
    }

    public void complete() {
        this.status = QuoteRequestStatus.COMPLETED;
        this.completedAt = LocalDateTime.now();
    }

    public void cancel(CanceledBy canceledBy, String reason) {
        this.status = QuoteRequestStatus.CANCELED;
        this.canceledBy = canceledBy;
        this.cancelReason = reason;
    }
}
