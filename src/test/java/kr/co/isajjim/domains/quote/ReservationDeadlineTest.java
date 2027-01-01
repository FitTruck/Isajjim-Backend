package kr.co.isajjim.domains.quote;

import kr.co.isajjim.domains.payment.domain.service.FeePolicy;
import kr.co.isajjim.domains.payment.domain.service.MovingPaymentService;
import kr.co.isajjim.domains.payment.domain.service.SettlementService;
import kr.co.isajjim.domains.payment.persistence.entity.MovingPayment;
import kr.co.isajjim.domains.payment.persistence.repository.MovingPaymentRepository;
import kr.co.isajjim.domains.payment.persistence.repository.MovingRefundRepository;
import kr.co.isajjim.domains.payment.persistence.repository.SettlementRepository;
import kr.co.isajjim.domains.quote.application.scheduler.ReservationScheduler;
import kr.co.isajjim.domains.quote.domain.constant.CanceledBy;
import kr.co.isajjim.domains.quote.domain.constant.PartnerQuoteStatus;
import kr.co.isajjim.domains.quote.domain.constant.QuoteNotificationType;
import kr.co.isajjim.domains.quote.domain.constant.QuoteRequestStatus;
import kr.co.isajjim.domains.quote.domain.event.QuoteNotificationEvent;
import kr.co.isajjim.domains.quote.domain.service.QuoteNotifier;
import kr.co.isajjim.domains.quote.domain.service.QuoteService;
import kr.co.isajjim.domains.quote.domain.service.ReservationDeadlineService;
import kr.co.isajjim.domains.quote.domain.service.ReservationDeadlines;
import kr.co.isajjim.domains.quote.persistence.entity.PartnerQuote;
import kr.co.isajjim.domains.quote.persistence.entity.QuoteRequest;
import kr.co.isajjim.domains.quote.persistence.repository.PartnerQuoteRepository;
import kr.co.isajjim.domains.quote.persistence.repository.QuoteRequestRepository;
import kr.co.isajjim.domains.user.domain.constant.MovingScale;
import kr.co.isajjim.global.common.ResponseCode;
import kr.co.isajjim.global.exception.BaseException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DataJpaTest(showSql = false)
@ActiveProfiles("test")
@TestPropertySource(properties = "payment.fee-rate-percent=10")
@RecordApplicationEvents
@Import({ReservationScheduler.class, ReservationDeadlineService.class, QuoteService.class, QuoteNotifier.class,
        MovingPaymentService.class, SettlementService.class, FeePolicy.class})
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class ReservationDeadlineTest {

    private static final long CUSTOMER = 10L;
    private static final long PARTNER = 20L;
    private static final long PRICE = 400_000L;

    @Autowired private ReservationScheduler scheduler;
    @Autowired private QuoteService quoteService;
    @Autowired private MovingPaymentService paymentService;
    @Autowired private QuoteRequestRepository requests;
    @Autowired private PartnerQuoteRepository quotes;
    @Autowired private MovingPaymentRepository payments;
    @Autowired private MovingRefundRepository refunds;
    @Autowired private SettlementRepository settlements;
    @Autowired private TransactionTemplate transactions;
    @Autowired private ApplicationEvents events;

    @BeforeEach
    @AfterEach
    void cleanUp() {
        refunds.deleteAll();
        payments.deleteAll();
        settlements.deleteAll();
        quotes.deleteAll();
        requests.deleteAll();
    }

    @DisplayName("결제 기한은 24시간과 이사 전날 18시 중 빠른 때이고, 최소 2시간을 주며 이사 당일로 넘기지 않는다.")
    @Test
    void decidesPaymentDeadline() {
        LocalDate moving = LocalDate.of(2027, 1, 10);
        assertThat(ReservationDeadlines.paymentDueAt(at(5, 10), moving)).isEqualTo(at(6, 10));
        assertThat(ReservationDeadlines.paymentDueAt(at(8, 20), moving)).isEqualTo(at(9, 18));
        assertThat(ReservationDeadlines.paymentDueAt(at(9, 17), moving)).isEqualTo(at(9, 19));
        assertThat(ReservationDeadlines.paymentDueAt(at(9, 23), moving)).isNull();
        assertThat(ReservationDeadlines.paymentDueAt(at(10, 9), moving)).isNull();
    }

    @DisplayName("결제하지 않으면 3시간 전에 한 번 알리고, 기한이 지나면 예약을 취소해 업체 일정을 비운다.")
    @Test
    void cancelsUnpaidReservation() {
        Long id = select(LocalDate.now().plusDays(5));
        LocalDateTime dueAt = find(id).getPaymentDueAt();
        assertThat(dueAt).isBetween(LocalDateTime.now().plusHours(23), LocalDateTime.now().plusHours(24));
        events.clear();

        scheduler.run(dueAt.minusHours(4));
        assertThat(notified()).isEmpty();
        scheduler.run(dueAt.minusHours(3));
        scheduler.run(dueAt.minusMinutes(1));
        assertThat(notified()).containsExactly(QuoteNotificationType.PAYMENT_DUE_SOON);

        scheduler.run(dueAt);
        scheduler.run(dueAt.plusMinutes(1));
        QuoteRequest canceled = find(id);
        assertThat(canceled.getStatus()).isEqualTo(QuoteRequestStatus.CANCELED);
        assertThat(canceled.getCanceledBy()).isEqualTo(CanceledBy.SYSTEM);
        assertThat(quotes.findBookedDays(List.of(PARTNER), List.of(canceled.getMovingDate()))).isEmpty();
        assertThat(notified()).containsExactly(QuoteNotificationType.PAYMENT_DUE_SOON,
                QuoteNotificationType.CANCELED_BY_CUSTOMER, QuoteNotificationType.CANCELED_BY_PARTNER);
    }

    @DisplayName("결제했거나 결제 결과를 기다리는 예약은 기한이 지나도 취소하지 않고, 결제가 실패로 끝나면 취소한다.")
    @Test
    void keepsPaidOrConfirmingReservation() {
        Long paid = select(LocalDate.now().plusDays(5));
        Long confirming = select(LocalDate.now().plusDays(6));
        LocalDateTime late = LocalDateTime.now().plusDays(2);
        scheduler.run(find(confirming).getPaymentDueAt().minusHours(1));
        startPayment(paid, "paid");
        startPayment(confirming, "confirming");
        paymentService.complete("paid", LocalDateTime.now());

        scheduler.run(late);
        assertThat(find(paid).getPaymentDueAt()).isNull();
        assertThat(List.of(find(paid), find(confirming))).allMatch(QuoteRequest::isReserved);

        paymentService.fail("confirming");
        scheduler.run(late);
        assertThat(find(paid).isReserved()).isTrue();
        assertThat(find(confirming).getStatus()).isEqualTo(QuoteRequestStatus.CANCELED);
    }

    @DisplayName("이사 당일에는 취소하지 않고, 미리 알리지 못한 예약에는 알린 뒤 2시간을 새로 준다.")
    @Test
    void doesNotCancelOnMovingDayOrWithoutReminder() {
        Long reminded = select(LocalDate.now().plusDays(5));
        LocalDateTime dueAt = find(reminded).getPaymentDueAt();
        scheduler.run(dueAt.minusHours(1));
        Long missed = select(LocalDate.now().plusDays(6));
        scheduler.run(LocalDate.now().plusDays(5).atStartOfDay());
        assertThat(find(reminded).isReserved()).isTrue();
        assertThat(find(reminded).getPaymentDueAt()).isNull();

        LocalDateTime resumedAt = LocalDate.now().plusDays(5).atStartOfDay();
        assertThat(find(missed).getPaymentDueAt()).isEqualTo(resumedAt.plusHours(2));
        scheduler.run(resumedAt.plusMinutes(119));
        assertThat(find(missed).isReserved()).isTrue();
        scheduler.run(resumedAt.plusHours(2));
        assertThat(find(missed).getStatus()).isEqualTo(QuoteRequestStatus.CANCELED);
    }

    @DisplayName("완료 요청보다 늦게 결제하면 결제한 때부터 3일을 세고 그동안 매일 알린다.")
    @Test
    void countsFromLatePayment() {
        Long id = select(LocalDate.now());
        requestCompletion(id);
        LocalDateTime paidAt = find(id).getCompletionRequestedAt().plusHours(100);
        startPayment(id, "late");
        paymentService.complete("late", paidAt);
        events.clear();

        scheduler.run(paidAt.plusMinutes(1));
        assertThat(notified()).isEmpty();
        scheduler.run(paidAt.plusHours(24));
        scheduler.run(paidAt.plusHours(48));
        assertThat(notified()).hasSize(2).containsOnly(QuoteNotificationType.COMPLETION_REQUESTED);
        assertThat(find(id).isReserved()).isTrue();
        scheduler.run(paidAt.plusHours(72));
        assertThat(find(id).getStatus()).isEqualTo(QuoteRequestStatus.COMPLETED);
    }

    @DisplayName("답하지 않은 인하는 적용해 차액을 환불하고, 인상은 적용하지 않은 채 자동으로 완료한다.")
    @Test
    void appliesOnlyPriceCutOnAutoCompletion() {
        Long cut = select(LocalDate.now());
        Long raised = select(LocalDate.now());
        for (Long id : List.of(cut, raised)) {
            pay(id);
            requestCompletion(id);
            transactions.executeWithoutResult(status -> quoteService.proposePrice(
                    quoteService.getForPartnerUpdate(id, PARTNER), id.equals(cut) ? 300_000L : 500_000L, "짐 변경"));
        }

        scheduler.run(LocalDateTime.now().plusDays(3).plusMinutes(1));

        assertThat(List.of(find(cut), find(raised)))
                .allMatch(request -> request.getStatus() == QuoteRequestStatus.COMPLETED);
        assertThat(settlements.findAll()).extracting("paidAmount").containsExactlyInAnyOrder(300_000L, PRICE);
    }

    @DisplayName("완료 요청에 답이 없으면 매일 알리고 3일 뒤 자동으로 완료한다. 업체가 다시 요청해도 미뤄지지 않는다.")
    @Test
    void completesAfterThreeDays() {
        Long id = select(LocalDate.now());
        pay(id);
        requestCompletion(id);
        LocalDateTime requestedAt = find(id).getCompletionRequestedAt();
        requestCompletion(id);
        assertThat(find(id).getCompletionRequestedAt()).isEqualTo(requestedAt);
        events.clear();

        scheduler.run(requestedAt.plusHours(23));
        assertThat(notified()).isEmpty();
        for (int hours : List.of(24, 25, 48, 71)) {
            scheduler.run(requestedAt.plusHours(hours));
        }
        assertThat(events.stream(QuoteNotificationEvent.class).map(QuoteNotificationEvent::body))
                .hasSize(2).satisfiesExactly(first -> assertThat(first).contains("2일 안에"),
                        second -> assertThat(second).contains("1일 안에"));
        assertThat(find(id).isReserved()).isTrue();

        scheduler.run(requestedAt.plusHours(72));
        scheduler.run(requestedAt.plusHours(73));
        assertThat(find(id).getStatus()).isEqualTo(QuoteRequestStatus.COMPLETED);
        assertThat(settlements.findAll()).singleElement().extracting("paidAmount").isEqualTo(PRICE);
        assertThat(notified()).endsWith(QuoteNotificationType.MOVING_COMPLETED, QuoteNotificationType.AUTO_COMPLETED);
    }

    @DisplayName("결제하지 않았거나 고객이 문제를 알린 이사는 자동으로 완료하지 않는다.")
    @Test
    void doesNotCompleteUnpaidOrDisputedMove() {
        Long unpaid = select(LocalDate.now());
        Long disputed = select(LocalDate.now());
        pay(disputed);
        requestCompletion(unpaid);
        requestCompletion(disputed);
        reportIssue(disputed);
        events.clear();

        scheduler.run(LocalDateTime.now().plusDays(4));

        assertThat(List.of(find(unpaid), find(disputed))).allMatch(QuoteRequest::isReserved);
        assertThat(notified()).isEmpty();
        assertThat(quoteService.getOpenIssues(PageRequest.of(0, 20))).extracting(QuoteRequest::getId).containsExactly(disputed);
        assertCode(() -> reportIssue(disputed), ResponseCode.INVALID_QUOTE_STATUS);

        // 문제를 알린 뒤에도 고객이나 관리자가 완료할 수 있고, 그러면 처리할 목록에서 빠진다.
        transactions.executeWithoutResult(status -> quoteService.completeMoving(
                quoteService.getForUpdate(disputed), quoteService.getQuotes(disputed)));
        assertThat(quoteService.getOpenIssues(PageRequest.of(0, 20))).isEmpty();
    }

    @DisplayName("이사 전에는 문제를 알릴 수 없다.")
    @Test
    void rejectsIssueBeforeMovingDay() {
        Long id = select(LocalDate.now().plusDays(5));
        assertCode(() -> reportIssue(id), ResponseCode.MOVING_NOT_STARTED);
    }

    private Long select(LocalDate movingDate) {
        return transactions.execute(status -> {
            QuoteRequest request = requests.save(QuoteRequest.builder().estimateId(1L).customerId(CUSTOMER)
                    .movingDate(movingDate).movingScale(MovingScale.SMALL).startArea("제주").endArea("부산")
                    .requiredCapacityKg(1_000).expiresAt(LocalDateTime.now().plusDays(1)).build());
            PartnerQuote quote = quotes.save(PartnerQuote.receive(request, PARTNER));
            quote.send("업체", PRICE, null);
            quoteService.selectQuote(request, List.of(quote), quote, PRICE);
            assertThat(quote.getStatus()).isEqualTo(PartnerQuoteStatus.SELECTED);
            return request.getId();
        });
    }

    private void startPayment(Long id, String orderId) {
        MovingPayment payment = MovingPayment.ready(id, orderId, PRICE, 1_000);
        payment.startConfirmation("key-" + orderId);
        payments.save(payment);
    }

    private void pay(Long id) {
        startPayment(id, "order-" + id);
        paymentService.complete("order-" + id, LocalDateTime.now());
    }

    private void requestCompletion(Long id) {
        transactions.executeWithoutResult(status ->
                quoteService.requestCompletion(quoteService.getForPartnerUpdate(id, PARTNER)));
    }

    private void reportIssue(Long id) {
        transactions.executeWithoutResult(status -> quoteService.reportIssue(
                quoteService.getForUpdate(id), quoteService.getQuotes(id), "냉장고 파손"));
    }

    private QuoteRequest find(Long id) {
        return requests.findById(id).orElseThrow();
    }

    private List<QuoteNotificationType> notified() {
        return events.stream(QuoteNotificationEvent.class).map(QuoteNotificationEvent::type).toList();
    }

    private static LocalDateTime at(int day, int hour) {
        return LocalDateTime.of(2027, 1, day, hour, 0);
    }

    private static void assertCode(org.assertj.core.api.ThrowableAssert.ThrowingCallable call, ResponseCode code) {
        assertThatThrownBy(call).isInstanceOf(BaseException.class).extracting("responseCode").isEqualTo(code);
    }
}
