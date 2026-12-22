package kr.co.isajjim.domains.credit.application.usecase;

import kr.co.isajjim.domains.credit.application.mapper.CreditMapper;
import kr.co.isajjim.domains.credit.application.request.AdminCreditRefundRequest;
import kr.co.isajjim.domains.credit.application.response.AdminCreditBalanceOverviewResponse;
import kr.co.isajjim.domains.credit.application.response.AdminCreditRefundResponse;
import kr.co.isajjim.domains.credit.application.response.AdminCreditTransactionResponse;
import kr.co.isajjim.domains.credit.application.response.CreditBalanceResponse;
import kr.co.isajjim.domains.credit.application.response.CreditTransactionResponse;
import kr.co.isajjim.domains.credit.domain.service.CreditChargeOrderService;
import kr.co.isajjim.domains.credit.domain.service.CreditLedgerService;
import kr.co.isajjim.domains.credit.persistence.entity.CreditChargeOrder;
import kr.co.isajjim.global.annotation.UseCase;
import kr.co.isajjim.infra.toss.domain.service.TossPaymentClient;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

@UseCase
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class AdminCreditUseCase {

    private final CreditLedgerService creditLedgerService;
    private final CreditChargeOrderService creditChargeOrderService;
    private final TossPaymentClient tossPaymentClient;

    public CreditBalanceResponse getBalance(Long userId) {
        return CreditMapper.toBalanceResponse(creditLedgerService.getBalance(userId));
    }

    public Page<CreditTransactionResponse> getHistory(Long userId, Pageable pageable) {
        return creditLedgerService.getHistory(userId, pageable)
                .map(CreditMapper::fromCreditTransaction);
    }

    public Page<AdminCreditBalanceOverviewResponse> getBalanceOverview(String keyword, Pageable pageable) {
        return creditLedgerService.getBalanceOverview(normalize(keyword), pageable);
    }

    public Page<AdminCreditTransactionResponse> getAllTransactions(String keyword, Pageable pageable) {
        return creditLedgerService.getAllHistory(normalize(keyword), pageable);
    }

    private String normalize(String keyword) {
        return keyword == null || keyword.isBlank() ? null : keyword.trim();
    }

    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public AdminCreditRefundResponse refundCharge(Long chargeOrderId, AdminCreditRefundRequest request) {
        CreditChargeOrder order = creditChargeOrderService.reserveRefund(chargeOrderId, request.reason());
        tossPaymentClient.cancel(order.getPaymentKey(), order.getOrderId(), order.getAmount(), order.getRefundReason());

        CreditChargeOrder refunded = creditChargeOrderService.refundAndDeduct(chargeOrderId, LocalDateTime.now());
        return CreditMapper.toAdminRefundResponse(refunded, creditLedgerService.getBalance(refunded.getUser().getId()));
    }
}
