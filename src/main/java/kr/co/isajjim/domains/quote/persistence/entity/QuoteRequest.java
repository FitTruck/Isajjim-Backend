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
        @Index(name = "idx_quote_request_moving_date", columnList = "moving_date")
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
