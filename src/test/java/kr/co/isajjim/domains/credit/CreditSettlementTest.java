package kr.co.isajjim.domains.credit;

import kr.co.isajjim.domains.credit.application.request.AdminCreditRefundRequest;
import kr.co.isajjim.domains.credit.application.request.CreditChargeConfirmRequest;
import kr.co.isajjim.domains.credit.application.request.CreditChargeReadyRequest;
import kr.co.isajjim.domains.credit.application.usecase.AdminCreditUseCase;
import kr.co.isajjim.domains.credit.application.usecase.CreditUseCase;
import kr.co.isajjim.domains.credit.domain.constant.CreditChargeStatus;
import kr.co.isajjim.domains.credit.domain.constant.CreditTransactionType;
import kr.co.isajjim.domains.credit.domain.service.CreditChargeOrderService;
import kr.co.isajjim.domains.credit.domain.service.CreditLedgerService;
import kr.co.isajjim.domains.credit.persistence.entity.CreditChargeOrder;
import kr.co.isajjim.domains.credit.persistence.entity.CreditTransaction;
import kr.co.isajjim.domains.credit.persistence.repository.CreditChargeOrderRepository;
import kr.co.isajjim.domains.user.domain.constant.UserStatus;
import kr.co.isajjim.domains.user.domain.service.UserService;
import kr.co.isajjim.domains.user.persistence.entity.UserEntity;
import kr.co.isajjim.domains.user.persistence.repository.UserRepository;
import kr.co.isajjim.global.common.ResponseCode;
import kr.co.isajjim.global.exception.BaseException;
import kr.co.isajjim.global.security.constant.SocialProvider;
import kr.co.isajjim.infra.toss.domain.service.TossPaymentClient;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.Pageable;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.LocalDateTime;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@DataJpaTest(showSql = false, properties = "infra.toss.krw-per-credit=1")
@ActiveProfiles("test")
@Import({CreditUseCase.class, AdminCreditUseCase.class, CreditChargeOrderService.class,
        CreditLedgerService.class, UserService.class})
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class CreditSettlementTest {
    private static final AdminCreditRefundRequest REFUND = new AdminCreditRefundRequest("고객 요청");
    @Autowired private UserRepository users;
    @Autowired private CreditChargeOrderRepository orders;
    @Autowired private CreditUseCase credits;
    @Autowired private AdminCreditUseCase admin;
    @Autowired private CreditLedgerService ledger;
    @MockitoBean private TossPaymentClient toss;
    private Long userId;

    @BeforeEach
    void setUp() {
        userId = users.save(UserEntity.socialSignup("partner", "partner@example.org", SocialProvider.GOOGLE,
                UUID.randomUUID().toString(), UserStatus.ACTIVE)).getId();
        when(toss.confirm(anyString(), anyString(), anyLong())).thenReturn(LocalDateTime.now());
    }

    @DisplayName("충전 금액이 바뀌었거나 주문한 사용자가 아니면 토스에 결제 승인을 요청하지 않는다.")
    @Test
    void alteredAmountOrWrongOwnerNeverReachesToss() {
        var request = ready();
        assertThatThrownBy(() -> credits.confirmCharge(userId, new CreditChargeConfirmRequest(
                request.paymentKey(), request.orderId(), 200L)))
                .extracting("responseCode").isEqualTo(ResponseCode.CREDIT_CHARGE_AMOUNT_MISMATCH);
        assertThatThrownBy(() -> credits.confirmCharge(userId + 1, request))
                .extracting("responseCode").isEqualTo(ResponseCode.NOT_FOUND_CREDIT_CHARGE_ORDER);
        verifyNoInteractions(toss);
        assertThat(order(request).getStatus()).isEqualTo(CreditChargeStatus.READY);
    }

    @DisplayName("결제 승인을 중복 요청해도 크레딧은 한 번만 충전되고, 토스 호출 중에는 잠금을 잡지 않는다.")
    @Test
    void duplicateConfirmationCreditsExactlyOnceAndDoesNotLockDuringHttp() throws Exception {
        var request = ready();
        var gateway = new CyclicBarrier(2);
        when(toss.confirm(anyString(), anyString(), anyLong())).thenAnswer(call -> {
            assertThat(TransactionSynchronizationManager.isActualTransactionActive()).isFalse();
            gateway.await(5, TimeUnit.SECONDS);
            return LocalDateTime.now();
        });

        assertThat(concurrent(() -> confirm(request), () -> confirm(request))).isEqualTo(1);
        assertThat(ledger.getBalance(userId)).isEqualTo(100L);
        assertThat(ledger.getHistory(userId, Pageable.unpaged())).hasSize(1);
    }

    @DisplayName("첫 충전이 동시에 여러 건 들어와도 하나의 크레딧 잔액에 합산된다.")
    @Test
    void independentConcurrentFirstChargesShareOneBalance() throws Exception {
        var first = ready();
        var second = ready();
        assertThat(concurrent(() -> confirm(first), () -> confirm(second))).isEqualTo(2);
        assertThat(ledger.getBalance(userId)).isEqualTo(200L);
        assertThat(ledger.getHistory(userId, Pageable.unpaged())).extracting(CreditTransaction::getBalanceAfter)
                .containsExactlyInAnyOrder(100L, 200L);
    }

    @DisplayName("결제 승인 결과를 확인할 수 없으면 처음 결제 키로만 다시 승인할 수 있다.")
    @Test
    void uncertainConfirmationOnlyAllowsRetryWithOriginalKey() {
        var request = ready();
        when(toss.confirm(anyString(), anyString(), anyLong()))
                .thenThrow(new BaseException(ResponseCode.TOSS_PAYMENT_CONFIRM_FAILED))
                .thenReturn(LocalDateTime.now());
        assertThatThrownBy(() -> credits.confirmCharge(userId, request)).isInstanceOf(BaseException.class);
        assertThat(ledger.getBalance(userId)).isZero();
        assertThatThrownBy(() -> credits.confirmCharge(userId, new CreditChargeConfirmRequest(
                "other", request.orderId(), request.amount())))
                .extracting("responseCode").isEqualTo(ResponseCode.ALREADY_PROCESSED_CREDIT_CHARGE_ORDER);

        assertThat(credits.confirmCharge(userId, request).balance()).isEqualTo(100L);
        verify(toss, times(2)).confirm(request.paymentKey(), request.orderId(), request.amount());
    }

    @DisplayName("보유 크레딧이 환불 금액보다 적으면 토스 호출 전에 환불을 막는다.")
    @Test
    void insufficientCreditsBlockCancellationBeforeExternalCall() {
        var request = ready();
        credits.confirmCharge(userId, request);
        ledger.consume(userId, 1L, "TEST", 1L);
        Long id = order(request).getId();

        assertThatThrownBy(() -> admin.refundCharge(id, REFUND))
                .extracting("responseCode").isEqualTo(ResponseCode.INSUFFICIENT_CREDIT);
        verify(toss, never()).cancel(anyString(), anyString(), anyLong(), anyString());
        assertThat(order(request).getStatus()).isEqualTo(CreditChargeStatus.DONE);
        assertThat(ledger.getBalance(userId)).isEqualTo(99L);
    }

    @DisplayName("환불 결과를 확인할 수 없으면 재시도하는 동안 크레딧을 묶어 두고, 환불은 한 번만 정산된다.")
    @Test
    void uncertainRefundHoldsCreditsAcrossRetryAndSettlesOnce() {
        var request = ready();
        credits.confirmCharge(userId, request);
        Long id = order(request).getId();
        doAnswer(call -> {
            assertThat(TransactionSynchronizationManager.isActualTransactionActive()).isFalse();
            assertThat(ledger.getBalance(userId)).isZero();
            throw new BaseException(ResponseCode.TOSS_PAYMENT_CANCEL_FAILED);
        }).doNothing().when(toss).cancel(request.paymentKey(), request.orderId(), request.amount(), REFUND.reason());

        assertThatThrownBy(() -> admin.refundCharge(id, REFUND)).isInstanceOf(BaseException.class);
        assertThat(order(request).getStatus()).isEqualTo(CreditChargeStatus.REFUNDING);
        assertThatThrownBy(() -> ledger.consume(userId, 1L, "TEST", 1L))
                .extracting("responseCode").isEqualTo(ResponseCode.INSUFFICIENT_CREDIT);
        assertThatThrownBy(() -> admin.refundCharge(id, new AdminCreditRefundRequest("변경")))
                .extracting("responseCode").isEqualTo(ResponseCode.CREDIT_CHARGE_ORDER_NOT_REFUNDABLE);

        assertThat(admin.refundCharge(id, REFUND).balance()).isZero();
        assertThatThrownBy(() -> admin.refundCharge(id, REFUND))
                .extracting("responseCode").isEqualTo(ResponseCode.CREDIT_CHARGE_ORDER_NOT_REFUNDABLE);
        assertThat(order(request).getStatus()).isEqualTo(CreditChargeStatus.REFUNDED);
        assertThat(ledger.getHistory(userId, Pageable.unpaged())).extracting(CreditTransaction::getType)
                .containsExactlyInAnyOrder(CreditTransactionType.CHARGE, CreditTransactionType.REFUND);
    }

    private CreditChargeConfirmRequest ready() {
        var order = credits.readyCharge(userId, new CreditChargeReadyRequest(100L));
        return new CreditChargeConfirmRequest("key_" + order.orderId(), order.orderId(), order.amount());
    }

    private CreditChargeOrder order(CreditChargeConfirmRequest request) {
        return orders.findByOrderIdAndUser_Id(request.orderId(), userId).orElseThrow();
    }

    private int confirm(CreditChargeConfirmRequest request) {
        try {
            credits.confirmCharge(userId, request);
            return 1;
        } catch (BaseException e) {
            assertThat(e.getResponseCode()).isEqualTo(ResponseCode.ALREADY_PROCESSED_CREDIT_CHARGE_ORDER);
            return 0;
        }
    }

    private int concurrent(Callable<Integer> first, Callable<Integer> second) throws Exception {
        var pool = Executors.newFixedThreadPool(2);
        try {
            var left = pool.submit(first);
            var right = pool.submit(second);
            return left.get(10, TimeUnit.SECONDS) + right.get(10, TimeUnit.SECONDS);
        } finally {
            pool.shutdownNow();
        }
    }
}
