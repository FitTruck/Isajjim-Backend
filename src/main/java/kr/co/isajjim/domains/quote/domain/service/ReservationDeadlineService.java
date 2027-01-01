package kr.co.isajjim.domains.quote.domain.service;

import kr.co.isajjim.domains.payment.domain.service.FeePolicy;
import kr.co.isajjim.domains.payment.domain.service.MovingPaymentService;
import kr.co.isajjim.domains.quote.domain.constant.CanceledBy;
import kr.co.isajjim.domains.quote.domain.constant.PartnerQuoteStatus;
import kr.co.isajjim.domains.quote.domain.constant.QuoteNotificationType;
import kr.co.isajjim.domains.quote.persistence.entity.PartnerQuote;
import kr.co.isajjim.domains.quote.persistence.entity.QuoteRequest;
import kr.co.isajjim.domains.quote.persistence.repository.QuoteRequestRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;

// 결제하지 않은 예약을 취소하고, 고객이 답하지 않은 이사를 완료한다. 앱 결제가 켜져 있을 때만 동작한다.
// 요청을 잠근 뒤 조건을 다시 확인하므로 고객의 결제·완료·취소와 겹치거나 여러 서버가 함께 실행해도 한 번만 처리된다.
@Service
@RequiredArgsConstructor
public class ReservationDeadlineService {

    private static final String PAYMENT_EXPIRED = "기한 안에 결제하지 않아 예약이 자동으로 취소되었습니다.";

    private final QuoteRequestRepository quoteRequestRepository;
    private final QuoteService quoteService;
    private final MovingPaymentService movingPaymentService;
    private final QuoteNotifier quoteNotifier;
    private final FeePolicy feePolicy;

    public List<Long> getPaymentDueIds(LocalDateTime now) {
        return feePolicy.isEnabled()
                ? quoteRequestRepository.findIdsByPaymentDueBefore(now.plus(ReservationDeadlines.PAYMENT_REMINDER))
                : List.of();
    }

    public List<Long> getAwaitingCompletionIds(LocalDateTime now) {
        return feePolicy.isEnabled()
                ? quoteRequestRepository.findIdsAwaitingCompletion(
                        now.minus(ReservationDeadlines.COMPLETION_REMINDER_INTERVAL))
                : List.of();
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void handlePaymentDue(Long quoteRequestId, LocalDateTime now) {
        QuoteRequest request = quoteService.getForUpdate(quoteRequestId);
        // 결제 결과를 기다리는 중이면 결과가 나온 뒤 다시 확인한다.
        if (!request.isReserved() || request.getPaymentDueAt() == null
                || movingPaymentService.hasPaidOrConfirming(quoteRequestId)) {
            return;
        }
        boolean overdue = !now.isBefore(request.getPaymentDueAt());
        if (overdue && request.getPaymentRemindedAt() == null) {
            // 서버가 멈췄거나 앱 결제가 꺼져 있어 미리 알리지 못했다.
            request.startPaymentDeadline(ReservationDeadlines.extendedPaymentDueAt(now, request.getMovingDate()));
        } else if (!now.isBefore(request.getMovingDate().atStartOfDay())) {
            // 이미 시작한 이사는 취소하지 않는다.
            request.clearPaymentDeadline();
        }
        if (request.getPaymentDueAt() == null) {
            return;
        }
        if (!now.isBefore(request.getPaymentDueAt())) {
            List<Long> partnerIds = quoteService.cancelRequest(
                    request, quoteService.getQuotes(quoteRequestId), CanceledBy.SYSTEM, PAYMENT_EXPIRED);
            quoteNotifier.notify(partnerIds, QuoteNotificationType.CANCELED_BY_CUSTOMER, request,
                    "고객이 기한 안에 결제하지 않아 예약이 자동으로 취소되었습니다.");
            quoteNotifier.notify(request.getCustomerId(), QuoteNotificationType.CANCELED_BY_PARTNER, request,
                    PAYMENT_EXPIRED + (quoteService.isRequestable(request.getMovingDate(), now.toLocalDate())
                            ? " 견적은 다시 요청할 수 있습니다." : " 이사 날짜를 바꾸면 견적을 다시 요청할 수 있습니다."));
        } else if (request.getPaymentRemindedAt() == null) {
            request.markPaymentReminded(now);
            quoteNotifier.notify(request.getCustomerId(), QuoteNotificationType.PAYMENT_DUE_SOON, request,
                    "곧 결제 기한이 끝납니다. 결제하지 않으면 예약이 자동으로 취소됩니다.");
        }
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void handleAwaitingCompletion(Long quoteRequestId, LocalDateTime now) {
        QuoteRequest request = quoteService.getForUpdate(quoteRequestId);
        List<PartnerQuote> quotes = quoteService.getQuotes(quoteRequestId);
        LocalDateTime completeAt = quoteService.getAutoCompleteAt(
                request, quotes, movingPaymentService.getPayments(List.of(quoteRequestId)));
        if (completeAt == null) {
            return;
        }
        if (!now.isBefore(completeAt)) {
            applyPriceCut(request, quotes);
            PartnerQuote completed = quoteService.completeMoving(request, quotes);
            quoteNotifier.notify(completed.getPartnerId(), QuoteNotificationType.MOVING_COMPLETED, request,
                    "고객이 3일 동안 답하지 않아 이사가 자동으로 완료되었습니다.");
            quoteNotifier.notify(request.getCustomerId(), QuoteNotificationType.AUTO_COMPLETED, request,
                    "3일 동안 답이 없어 이사가 자동으로 완료되었습니다.");
        } else if (!now.isBefore(ReservationDeadlines.nextCompletionReminderAt(
                completeAt, request.getCompletionRemindedAt()))) {
            request.markCompletionReminded(now);
            long days = (long) Math.ceil(Duration.between(now, completeAt).toMinutes() / (24 * 60.0));
            quoteNotifier.notify(request.getCustomerId(), QuoteNotificationType.COMPLETION_REQUESTED, request,
                    "이사를 잘 마쳤는지 확인해주세요. " + days + "일 안에 답이 없으면 자동으로 완료됩니다.");
        }
    }

    // 업체가 제안한 인하는 고객에게 유리하므로 답이 없어도 적용하고 차액을 환불한다. 인상은 동의 없이 적용하지 않는다.
    private void applyPriceCut(QuoteRequest request, List<PartnerQuote> quotes) {
        quotes.stream()
                .filter(quote -> quote.getStatus() == PartnerQuoteStatus.SELECTED)
                .filter(quote -> quote.getProposedPrice() != null && quote.getProposedPrice() < quote.getPrice())
                .findFirst()
                .ifPresent(quote -> quoteService.answerPriceChange(request, true, quote.getProposedPrice()));
    }
}
