package kr.co.isajjim.domains.quote.persistence.entity;

import jakarta.persistence.*;
import kr.co.isajjim.domains.quote.domain.constant.PartnerQuoteStatus;
import kr.co.isajjim.global.base.entity.BaseEntity;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

// 견적 요청을 받은 업체마다 한 행. 업체가 답하면 견적 내용이 채워진다.
@Entity
@Getter
@Table(name = "partner_quote",
        uniqueConstraints = @UniqueConstraint(name = "uk_partner_quote", columnNames = {"quote_request_id", "partner_id"}),
        indexes = @Index(name = "idx_partner_quote_partner", columnList = "partner_id, status"))
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class PartnerQuote extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "partner_quote_id")
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "quote_request_id", nullable = false)
    private QuoteRequest quoteRequest;

    // 업체 계정의 유저 ID
    @Column(nullable = false)
    private Long partnerId;

    // 업체가 탈퇴해도 고객의 이사 내역에 남도록 견적을 보낸 시점의 이름을 저장한다.
    private String companyName;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private PartnerQuoteStatus status;

    private Long price;

    @Column(length = 2000)
    private String message;

    private LocalDateTime sentAt;

    // 예약 뒤 업체가 요청했고 고객이 아직 답하지 않은 금액과 이유
    private Long proposedPrice;

    @Column(length = 500)
    private String proposedReason;

    public static PartnerQuote receive(QuoteRequest quoteRequest, Long partnerId) {
        PartnerQuote quote = new PartnerQuote();
        quote.quoteRequest = quoteRequest;
        quote.partnerId = partnerId;
        quote.status = PartnerQuoteStatus.RECEIVED;
        return quote;
    }

    public void send(String companyName, long price, String message) {
        this.companyName = companyName;
        this.price = price;
        this.message = message;
        this.sentAt = LocalDateTime.now();
        this.status = PartnerQuoteStatus.SENT;
    }

    public void withdraw() {
        clearQuote();
        this.status = PartnerQuoteStatus.RECEIVED;
    }

    public void decline() {
        clearQuote();
        this.status = PartnerQuoteStatus.DECLINED;
    }

    public void updateStatus(PartnerQuoteStatus status) {
        this.status = status;
    }

    public void proposePrice(long price, String reason) {
        this.proposedPrice = price;
        this.proposedReason = reason;
    }

    public void answerProposal(boolean accepted) {
        if (accepted) {
            this.price = this.proposedPrice;
        }
        this.proposedPrice = null;
        this.proposedReason = null;
    }

    public boolean isAwaitingChoice() {
        return status == PartnerQuoteStatus.RECEIVED || status == PartnerQuoteStatus.SENT;
    }

    // 고객이 아직 업체를 고르지 않았고 업체도 견적을 보낼 수 있거나 보낸 상태인지
    public boolean isUndecided() {
        return (isAwaitingChoice() || status == PartnerQuoteStatus.DECLINED) && quoteRequest.isOpen();
    }

    private void clearQuote() {
        this.price = null;
        this.message = null;
        this.sentAt = null;
    }
}
