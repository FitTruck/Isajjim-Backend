package kr.co.isajjim.domains.credit.application.usecase;

import kr.co.isajjim.domains.credit.application.mapper.CreditMapper;
import kr.co.isajjim.domains.credit.application.request.CreditChargeConfirmRequest;
import kr.co.isajjim.domains.credit.application.request.CreditChargeReadyRequest;
import kr.co.isajjim.domains.credit.application.response.CreditBalanceResponse;
import kr.co.isajjim.domains.credit.application.response.CreditChargeConfirmResponse;
import kr.co.isajjim.domains.credit.application.response.CreditChargeReadyResponse;
import kr.co.isajjim.domains.credit.application.response.CreditTransactionResponse;
import kr.co.isajjim.domains.credit.domain.service.CreditChargeOrderService;
import kr.co.isajjim.domains.credit.domain.service.CreditLedgerService;
import kr.co.isajjim.domains.credit.persistence.entity.CreditChargeOrder;
import kr.co.isajjim.domains.user.domain.service.UserService;
import kr.co.isajjim.domains.user.persistence.entity.UserEntity;
import kr.co.isajjim.global.annotation.UseCase;
import kr.co.isajjim.global.common.ResponseCode;
import kr.co.isajjim.global.exception.BaseException;
import kr.co.isajjim.infra.toss.domain.service.TossPaymentClient;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.UUID;

@UseCase
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class CreditUseCase {

    @Value("${infra.toss.client-key}")
    private String clientKey;

    @Value("${infra.toss.success-url}")
    private String successUrl;

    @Value("${infra.toss.fail-url}")
    private String failUrl;

    @Value("${infra.toss.krw-per-credit}")
    private Long krwPerCredit;

    private final CreditChargeOrderService creditChargeOrderService;
    private final CreditLedgerService creditLedgerService;
    private final TossPaymentClient tossPaymentClient;
    private final UserService userService;

    @Transactional
    public CreditChargeReadyResponse readyCharge(Long userId, CreditChargeReadyRequest request) {
        validateAmount(request.amount());

        UserEntity user = userService.getReference(userId);
        String orderId = generateOrderId();
        Long creditAmount = request.amount() / krwPerCredit;
        String orderName = String.format("크레딧 충전 %,d원", request.amount());

        CreditChargeOrder order = creditChargeOrderService.createReady(user, orderId, orderName, request.amount(), creditAmount);
        return CreditMapper.toChargeReadyResponse(order, clientKey, successUrl, failUrl);
    }

    // 외부 호출 중에 DB 연결과 잠금을 유지하지 않는다.
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public CreditChargeConfirmResponse confirmCharge(Long userId, CreditChargeConfirmRequest request) {
        CreditChargeOrder order = creditChargeOrderService.startConfirmation(
                request.orderId(), userId, request.amount(), request.paymentKey());
        LocalDateTime approvedAt = tossPaymentClient.confirm(order.getPaymentKey(), order.getOrderId(), order.getAmount());
        CreditChargeOrder completed = creditChargeOrderService.completeAndCredit(
                order.getOrderId(), userId, order.getPaymentKey(), approvedAt);
        return CreditMapper.toChargeConfirmResponse(completed, creditLedgerService.getBalance(userId));
    }

    public CreditBalanceResponse getBalance(Long userId) {
        return CreditMapper.toBalanceResponse(creditLedgerService.getBalance(userId));
    }

    public Page<CreditTransactionResponse> getHistory(Long userId, Pageable pageable) {
        return creditLedgerService.getHistory(userId, pageable)
                .map(CreditMapper::fromCreditTransaction);
    }

    private void validateAmount(Long amount) {
        if (amount == null || amount <= 0 || krwPerCredit <= 0 || amount % krwPerCredit != 0) {
            throw new BaseException(ResponseCode.INVALID_CREDIT_CHARGE_AMOUNT);
        }
    }

    private String generateOrderId() {
        return "credit_" + UUID.randomUUID().toString().replace("-", "");
    }
}
