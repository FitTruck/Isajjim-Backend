package kr.co.isajjim.domains.payment;

import kr.co.isajjim.domains.payment.application.request.PaymentConfirmRequest;
import kr.co.isajjim.domains.payment.application.request.SettlementAccountRequest;
import kr.co.isajjim.domains.payment.application.response.PaymentReadyResponse;
import kr.co.isajjim.domains.payment.application.response.PaymentSummaryResponse;
import kr.co.isajjim.domains.payment.application.scheduler.PaymentScheduler;
import kr.co.isajjim.domains.payment.application.usecase.MovingPaymentUseCase;
import kr.co.isajjim.domains.payment.application.usecase.SettlementUseCase;
import kr.co.isajjim.domains.payment.domain.constant.MovingPaymentStatus;
import kr.co.isajjim.domains.payment.domain.constant.RefundStatus;
import kr.co.isajjim.domains.payment.domain.constant.SettlementStatus;
import kr.co.isajjim.domains.payment.domain.service.FeePolicy;
import kr.co.isajjim.domains.payment.domain.service.MovingPaymentService;
import kr.co.isajjim.domains.payment.domain.service.PaymentProcessor;
import kr.co.isajjim.domains.payment.domain.service.SettlementService;
import kr.co.isajjim.domains.payment.persistence.repository.MovingPaymentRepository;
import kr.co.isajjim.domains.payment.persistence.repository.MovingRefundRepository;
import kr.co.isajjim.domains.payment.persistence.repository.SettlementAccountRepository;
import kr.co.isajjim.domains.payment.persistence.repository.SettlementRepository;
import kr.co.isajjim.domains.quote.application.usecase.AdminQuoteUseCase;
import kr.co.isajjim.domains.quote.domain.constant.CanceledBy;
import kr.co.isajjim.domains.quote.domain.constant.PartnerQuoteStatus;
import kr.co.isajjim.domains.quote.domain.constant.QuoteRequestStatus;
import kr.co.isajjim.domains.quote.domain.service.QuoteClosingService;
import kr.co.isajjim.domains.quote.domain.service.QuoteNotifier;
import kr.co.isajjim.domains.quote.domain.service.QuoteService;
import kr.co.isajjim.domains.quote.persistence.entity.PartnerQuote;
import kr.co.isajjim.domains.quote.persistence.entity.QuoteRequest;
import kr.co.isajjim.domains.quote.persistence.repository.PartnerQuoteRepository;
import kr.co.isajjim.domains.quote.persistence.repository.QuoteRequestRepository;
import kr.co.isajjim.domains.user.domain.constant.MovingScale;
import kr.co.isajjim.domains.user.domain.service.PartnerProfileService;
import kr.co.isajjim.global.common.ResponseCode;
import kr.co.isajjim.global.exception.BaseException;
import kr.co.isajjim.infra.toss.application.dto.TossPaymentResponse;
import kr.co.isajjim.infra.toss.domain.service.TossPaymentClient;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageRequest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@DataJpaTest(showSql = false)
@ActiveProfiles("test")
@TestPropertySource(properties = "payment.fee-rate-percent=10.5")
@Import({AdminQuoteUseCase.class, MovingPaymentUseCase.class, SettlementUseCase.class, PaymentScheduler.class, PaymentProcessor.class,
        MovingPaymentService.class, SettlementService.class, FeePolicy.class, QuoteService.class, QuoteNotifier.class,
        QuoteClosingService.class})
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class MovingPaymentTest {

    private static final long CUSTOMER = 10L;
    private static final long PARTNER = 20L;
    private static final PageRequest PAGE = PageRequest.of(0, 20);

    @Autowired private MovingPaymentUseCase payments;
    @Autowired private AdminQuoteUseCase admin;
    @Autowired private SettlementUseCase settlementUseCase;
    @Autowired private MovingPaymentService paymentService;
    @Autowired private SettlementService settlementService;
    @Autowired private PaymentScheduler scheduler;
    @Autowired private QuoteService quoteService;
    @Autowired private QuoteClosingService closing;
    @Autowired private QuoteRequestRepository requests;
    @Autowired private PartnerQuoteRepository quotes;
    @Autowired private MovingPaymentRepository paymentRows;
    @Autowired private MovingRefundRepository refundRows;
    @Autowired private SettlementRepository settlementRows;
    @Autowired private SettlementAccountRepository accountRows;
    @Autowired private TransactionTemplate transactions;
    @Autowired private JdbcTemplate jdbc;
    @MockitoBean private TossPaymentClient toss;
    @MockitoBean private PartnerProfileService partnerProfiles;

    // 토스에 남은 결제. 승인하면 생기고 취소하면 잔액이 준다.
    private final Map<String, TossPaymentResponse> tossPayments = new HashMap<>();
    private Long requestId;

    @BeforeEach
    void setUp() {
        cleanUp();
        requestId = reserve(400_000L, LocalDate.now());

        when(toss.confirm(anyString(), anyString(), any())).thenAnswer(call ->
                approveAtToss(call.getArgument(0), call.getArgument(1), call.getArgument(2)));
        when(toss.find(anyString())).thenAnswer(call ->
                Optional.ofNullable(tossPayments.get(call.<String>getArgument(0))));
        doAnswer(call -> {
            TossPaymentResponse before = tossPayments.get(call.<String>getArgument(0));
            Long amount = call.getArgument(3);
            putAtToss(before.paymentKey(), before.orderId(), before.totalAmount(),
                    before.balanceAmount() - amount, "PARTIAL_CANCELED");
            return null;
        }).when(toss).cancelPartially(anyString(), anyString(), any(), any(), any(), anyString(), any());
    }

    @AfterEach
    void cleanUp() {
        refundRows.deleteAll();
        paymentRows.deleteAll();
        settlementRows.deleteAll();
        accountRows.deleteAll();
        quotes.deleteAll();
        requests.deleteAll();
    }

    @DisplayName("고객이 전액 결제해야 완료되고, 수수료를 뺀 금액이 3영업일 뒤 정산으로 잡힌다.")
    @Test
    void settlesPaidMoveMinusFee() {
        assertCode(this::completeMove, ResponseCode.PAYMENT_REQUIRED);
        assertThat(requests.findById(requestId).orElseThrow().getStatus()).isEqualTo(QuoteRequestStatus.RESERVED);

        pay("key");
        assertThat(summary(400_000L)).isEqualTo(new PaymentSummaryResponse(400_000L, 0, 0, false));
        assertCode(() -> payments.ready(requestId, CUSTOMER), ResponseCode.NOTHING_TO_PAY);
        completeMove();

        assertThat(settlementUseCase.getList(PARTNER, SettlementStatus.PENDING, PAGE).getContent()).singleElement()
                .satisfies(settlement -> {
                    assertThat(settlement.paidAmount()).isEqualTo(400_000L);
                    assertThat(settlement.feeAmount()).isEqualTo(42_000L);
                    assertThat(settlement.payoutAmount()).isEqualTo(358_000L);
                    assertThat(settlement.dueDate()).isAfter(LocalDate.now().plusDays(2));
                    assertThat(settlement.dueDate().getDayOfWeek()).isNotIn(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY);
                });
        assertThat(settlementUseCase.getList(PARTNER + 1, null, PAGE)).isEmpty();
    }

    @DisplayName("금액이 오르면 차액만 더 내고, 내리면 차액을 최근 결제부터 환불한다.")
    @Test
    void chargesOrRefundsTheDifference() {
        pay("first");
        changePrice(500_000L);
        assertCode(this::completeMove, ResponseCode.PAYMENT_REQUIRED);
        assertThat(pay("second").amount()).isEqualTo(100_000L);

        changePrice(350_000L);
        assertThat(summary(350_000L)).isEqualTo(new PaymentSummaryResponse(350_000L, 0, 150_000L, false));
        scheduler.retryRefunds();
        assertThat(tossPayments.get("second").balanceAmount()).isZero();
        assertThat(tossPayments.get("first").balanceAmount()).isEqualTo(350_000L);

        changePrice(300_000L);
        scheduler.retryRefunds();
        assertThat(tossPayments.get("first").balanceAmount()).isEqualTo(300_000L);
        assertThat(refundRows.findAll()).hasSize(3).allMatch(refund -> refund.getStatus() == RefundStatus.DONE);
        completeMove();
        assertThat(settlementRows.findAll()).singleElement()
                .extracting("paidAmount", "feeAmount").containsExactly(300_000L, 31_500L);
    }

    @DisplayName("예약을 취소하면 전액 환불하고, 토스 응답을 놓쳐도 두 번 환불하지 않는다.")
    @Test
    void refundsOnceEvenWhenResponseIsLost() {
        pay("key");
        cancel(CanceledBy.PARTNER);
        doAnswer(call -> {
            putAtToss("key", tossPayments.get("key").orderId(), 400_000L, 0L, "CANCELED");
            throw new BaseException(ResponseCode.TOSS_PAYMENT_CANCEL_FAILED);
        }).when(toss).cancelPartially(anyString(), anyString(), any(), any(), any(), anyString(), any());

        scheduler.retryRefunds();
        assertThat(refundRows.findAll()).singleElement().extracting("status").isEqualTo(RefundStatus.PENDING);
        scheduler.retryRefunds();
        scheduler.retryRefunds();

        assertThat(refundRows.findAll()).singleElement().extracting("status").isEqualTo(RefundStatus.DONE);
        verify(toss, times(1)).cancelPartially(anyString(), anyString(), any(), any(), any(), anyString(), any());
        assertCode(() -> payments.ready(requestId, CUSTOMER), ResponseCode.INVALID_QUOTE_STATUS);
        assertThat(settlementRows.count()).isZero();
    }

    @DisplayName("이사 당일부터는 고객이 취소해 환불받을 수 없고 업체만 취소할 수 있다.")
    @Test
    void customerCannotTakeMoneyBackOnMovingDay() {
        pay("key");
        assertCode(() -> cancel(CanceledBy.CUSTOMER), ResponseCode.CANCEL_PERIOD_ENDED);
        assertThat(refundRows.count()).isZero();
        cancel(CanceledBy.PARTNER);
        assertThat(refundRows.count()).isOne();
    }

    @DisplayName("승인 응답을 놓쳐도 토스에서 결과를 확인해 결제를 끝낸다.")
    @Test
    void recoversLostApproval() {
        when(toss.confirm(anyString(), anyString(), any())).thenAnswer(call -> {
            approveAtToss(call.getArgument(0), call.getArgument(1), call.getArgument(2));
            throw new BaseException(ResponseCode.TOSS_PAYMENT_CONFIRM_FAILED);
        });
        pay("key");
        assertThat(summary(400_000L).unpaidAmount()).isZero();
    }

    @DisplayName("결과를 모르는 결제가 있으면 새 결제와 완료를 막고, 만료되면 다시 결제할 수 있다.")
    @Test
    void blocksUntilUnknownPaymentIsResolved() {
        when(toss.confirm(anyString(), anyString(), any()))
                .thenThrow(new BaseException(ResponseCode.TOSS_PAYMENT_CONFIRM_FAILED));
        assertCode(() -> pay("lost"), ResponseCode.TOSS_PAYMENT_CONFIRM_FAILED);
        assertCode(() -> payments.ready(requestId, CUSTOMER), ResponseCode.PAYMENT_IN_PROGRESS);
        assertCode(this::completeMove, ResponseCode.PAYMENT_IN_PROGRESS);

        scheduler.reconcilePayments(LocalDateTime.now().plusMinutes(10));
        assertThat(summary(400_000L).confirming()).isTrue();
        scheduler.reconcilePayments(LocalDateTime.now().plusMinutes(41));
        assertThat(paymentRows.findAll()).singleElement().extracting("status").isEqualTo(MovingPaymentStatus.FAILED);
        assertThat(payments.ready(requestId, CUSTOMER).amount()).isEqualTo(400_000L);
    }

    @DisplayName("승인을 기다리는 사이 예약이 취소되면 승인된 돈을 바로 환불한다.")
    @Test
    void refundsPaymentApprovedAfterCancellation() {
        when(toss.confirm(anyString(), anyString(), any())).thenAnswer(call -> {
            cancel(CanceledBy.PARTNER);
            return approveAtToss(call.getArgument(0), call.getArgument(1), call.getArgument(2));
        });
        pay("key");
        scheduler.retryRefunds();
        assertThat(tossPayments.get("key").balanceAmount()).isZero();
        assertThat(summary(0)).isEqualTo(new PaymentSummaryResponse(0, 0, 400_000L, false));
    }

    @DisplayName("카드가 거절되면 바로 새로 결제할 수 있다.")
    @Test
    void allowsRetryAfterDecline() {
        when(toss.confirm(anyString(), anyString(), any())).thenAnswer(call -> {
            putAtToss(call.getArgument(0), call.getArgument(1), call.getArgument(2), 0L, "ABORTED");
            throw new BaseException(ResponseCode.TOSS_PAYMENT_CONFIRM_FAILED);
        });
        assertCode(() -> pay("declined"), ResponseCode.PAYMENT_FAILED);
        assertThat(payments.ready(requestId, CUSTOMER).amount()).isEqualTo(400_000L);
    }

    @DisplayName("다른 고객이거나 금액이 다르거나 결제창을 연 뒤 가격이 바뀌면 승인하지 않는다.")
    @Test
    void rejectsForeignAndStalePayments() {
        PaymentReadyResponse ready = payments.ready(requestId, CUSTOMER);
        var request = new PaymentConfirmRequest("key", ready.orderId(), 400_000L);
        assertCode(() -> payments.ready(requestId, CUSTOMER + 1), ResponseCode.NOT_FOUND_QUOTE_REQUEST);
        assertCode(() -> payments.confirm(requestId, CUSTOMER + 1, request), ResponseCode.NOT_FOUND_QUOTE_REQUEST);
        assertCode(() -> payments.confirm(requestId, CUSTOMER,
                new PaymentConfirmRequest("key", ready.orderId(), 1L)), ResponseCode.PAYMENT_AMOUNT_CHANGED);
        assertCode(() -> payments.confirm(requestId, CUSTOMER,
                new PaymentConfirmRequest("key", "unknown", 400_000L)), ResponseCode.NOT_FOUND_PAYMENT);
        changePrice(450_000L);
        assertCode(() -> payments.confirm(requestId, CUSTOMER, request), ResponseCode.PAYMENT_AMOUNT_CHANGED);
        verify(toss, never()).confirm(anyString(), anyString(), any());
    }

    @DisplayName("결제창 두 개에서 동시에 승인해도 한 번만 결제된다.")
    @Test
    void approvesOnlyOneOfTwoConcurrentPayments() throws Exception {
        List<PaymentReadyResponse> opened = List.of(
                payments.ready(requestId, CUSTOMER), payments.ready(requestId, CUSTOMER));
        var barrier = new CyclicBarrier(2);
        var pool = Executors.newFixedThreadPool(2);
        List<Boolean> results = new ArrayList<>();
        try {
            List<Future<Boolean>> futures = new ArrayList<>();
            for (PaymentReadyResponse ready : opened) {
                futures.add(pool.submit(() -> {
                    barrier.await(5, TimeUnit.SECONDS);
                    try {
                        payments.confirm(requestId, CUSTOMER,
                                new PaymentConfirmRequest("key-" + ready.orderId(), ready.orderId(), ready.amount()));
                        return true;
                    } catch (BaseException e) {
                        return false;
                    }
                }));
            }
            for (Future<Boolean> future : futures) {
                results.add(future.get(20, TimeUnit.SECONDS));
            }
        } finally {
            pool.shutdownNow();
        }
        assertThat(results).containsExactlyInAnyOrder(true, false);
        verify(toss, times(1)).confirm(anyString(), anyString(), any());
        assertThat(summary(400_000L).paidAmount()).isEqualTo(400_000L);
    }

    @DisplayName("계좌가 있어야 지급 완료로 바꿀 수 있고, 정산이 남은 업체는 탈퇴할 수 없다.")
    @Test
    void paysOutOnceAndProtectsAccount() {
        pay("key");
        completeMove();
        Long settlementId = settlementRows.findAll().get(0).getId();
        assertCode(() -> settlementUseCase.payOut(settlementId), ResponseCode.SETTLEMENT_ACCOUNT_REQUIRED);

        var account = settlementUseCase.updateAccount(PARTNER,
                new SettlementAccountRequest("국민은행", "12345678901234", "이사찜"));
        assertThat(account.accountNumber()).isEqualTo("**********1234");
        assertThat(jdbc.queryForObject("select account_number from settlement_account", String.class))
                .doesNotContain("12345678901234");
        assertThat(settlementUseCase.getAll(SettlementStatus.PENDING, PAGE).getContent()).singleElement()
                .extracting("accountNumber").isEqualTo("12345678901234");
        assertCode(this::withdrawPartner, ResponseCode.UNPAID_SETTLEMENT);

        assertThat(settlementUseCase.payOut(settlementId).accountNumber()).isEqualTo("**********1234");
        assertCode(() -> settlementUseCase.payOut(settlementId), ResponseCode.ALREADY_PAID_SETTLEMENT);
        withdrawPartner();
        assertThat(accountRows.count()).isZero();
        assertThat(settlementRows.count()).isOne();
    }

    @DisplayName("이사 날짜가 된 예약은 업체 승인을 취소해도 자동 환불하지 않고, 관리자가 완료하거나 취소한다.")
    @Test
    void adminResolvesReservationsOnMovingDay() {
        pay("key");
        assertCode(() -> transactions.executeWithoutResult(status -> closing.closeForRevokedPartner(PARTNER)),
                ResponseCode.UNFINISHED_MOVING);
        assertThat(refundRows.count()).isZero();
        admin.complete(requestId);
        assertThat(settlementRows.count()).isOne();
        assertCode(() -> admin.cancel(requestId, "중복"), ResponseCode.INVALID_QUOTE_STATUS);

        requestId = reserve(200_000L, LocalDate.now());
        pay("no-show");
        admin.cancel(requestId, "업체가 오지 않음");
        scheduler.retryRefunds();
        assertThat(tossPayments.get("no-show").balanceAmount()).isZero();
        assertThat(requests.findById(requestId).orElseThrow().getCanceledBy()).isEqualTo(CanceledBy.ADMIN);
    }

    @DisplayName("결제가 켜져 있으면 정산 계좌를 등록한 업체만 견적을 보낼 수 있다.")
    @Test
    void requiresAccountBeforeQuoting() {
        assertCode(() -> settlementService.validateAccount(PARTNER), ResponseCode.SETTLEMENT_ACCOUNT_REQUIRED);
        settlementUseCase.updateAccount(PARTNER, new SettlementAccountRequest("국민은행", "12345678901234", "이사찜"));
        settlementService.validateAccount(PARTNER);
    }

    private PaymentReadyResponse pay(String key) {
        PaymentReadyResponse ready = payments.ready(requestId, CUSTOMER);
        payments.confirm(requestId, CUSTOMER, new PaymentConfirmRequest(key, ready.orderId(), ready.amount()));
        return ready;
    }

    private void changePrice(long price) {
        transactions.executeWithoutResult(status -> {
            QuoteRequest request = quoteService.getForCustomerUpdate(requestId, CUSTOMER);
            quoteService.proposePrice(quoteService.getForPartner(requestId, PARTNER), price, "변경");
            quoteService.answerPriceChange(request, true, price);
        });
    }

    private void completeMove() {
        transactions.executeWithoutResult(status -> quoteService.completeMoving(
                quoteService.getForCustomerUpdate(requestId, CUSTOMER), quoteService.getQuotes(requestId)));
    }

    private void cancel(CanceledBy by) {
        transactions.executeWithoutResult(status -> quoteService.cancelRequest(
                quoteService.getForUpdate(requestId), quoteService.getQuotes(requestId), by, "취소"));
    }

    private void withdrawPartner() {
        transactions.executeWithoutResult(status -> closing.closeForWithdrawal(PARTNER));
    }

    private PaymentSummaryResponse summary(long price) {
        return PaymentSummaryResponse.of(paymentService.getPayments(List.of(requestId)), price);
    }

    private synchronized LocalDateTime approveAtToss(String key, String orderId, Long amount) {
        putAtToss(key, orderId, amount, amount, "DONE");
        return LocalDateTime.now();
    }

    private void putAtToss(String key, String orderId, Long total, Long balance, String status) {
        tossPayments.put(key, new TossPaymentResponse(key, orderId, total, balance, "KRW", status,
                "2027-01-01T12:00:00+09:00"));
    }

    private Long reserve(long price, LocalDate movingDate) {
        QuoteRequest request = QuoteRequest.builder().estimateId(1L).customerId(CUSTOMER).movingDate(movingDate)
                .movingScale(MovingScale.SMALL).startArea("제주").endArea("부산").requiredCapacityKg(1_000)
                .expiresAt(LocalDateTime.now().plusDays(1)).build();
        request.reserve();
        PartnerQuote quote = PartnerQuote.receive(requests.save(request), PARTNER);
        quote.send("업체", price, null);
        quote.updateStatus(PartnerQuoteStatus.SELECTED);
        quotes.save(quote);
        return request.getId();
    }

    private static void assertCode(ThrowingCallable call, ResponseCode code) {
        assertThatThrownBy(call).extracting("responseCode").isEqualTo(code);
    }
}
