package kr.co.isajjim.domains.credit.domain.service;

import kr.co.isajjim.domains.credit.domain.constant.CreditChargeStatus;
import kr.co.isajjim.domains.credit.persistence.entity.CreditChargeOrder;
import kr.co.isajjim.domains.credit.persistence.repository.CreditChargeOrderRepository;
import kr.co.isajjim.domains.user.persistence.entity.UserEntity;
import kr.co.isajjim.global.common.ResponseCode;
import kr.co.isajjim.global.exception.BaseException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

@Service
@RequiredArgsConstructor
@Transactional
public class CreditChargeOrderService {

    private final CreditChargeOrderRepository orders;
    private final CreditLedgerService ledger;

    public CreditChargeOrder createReady(UserEntity user, String orderId, String orderName, Long amount, Long creditAmount) {
        return orders.save(CreditChargeOrder.create(user, orderId, orderName, amount, creditAmount));
    }

    public CreditChargeOrder startConfirmation(String orderId, Long userId, Long amount, String paymentKey) {
        CreditChargeOrder order = lockForOwner(orderId, userId);
        if (!order.getAmount().equals(amount)) {
            throw new BaseException(ResponseCode.CREDIT_CHARGE_AMOUNT_MISMATCH);
        }
        if (order.getStatus() == CreditChargeStatus.READY) {
            order.startConfirmation(paymentKey);
        } else {
            // 네트워크 오류 후 같은 주문과 결제 키로만 재시도할 수 있다.
            requireConfirmation(order, paymentKey);
        }
        return order;
    }

    public CreditChargeOrder completeAndCredit(String orderId, Long userId, String paymentKey, LocalDateTime approvedAt) {
        CreditChargeOrder order = lockForOwner(orderId, userId);
        requireConfirmation(order, paymentKey);
        ledger.charge(userId, order.getCreditAmount(), order.getId());
        order.complete(approvedAt);
        return order;
    }

    public CreditChargeOrder reserveRefund(Long id, String reason) {
        CreditChargeOrder order = lockOrder(id);
        if (order.getStatus() == CreditChargeStatus.REFUNDING && reason.equals(order.getRefundReason())) {
            return order;
        }
        if (order.getStatus() != CreditChargeStatus.DONE || order.getPaymentKey() == null) {
            throw new BaseException(ResponseCode.CREDIT_CHARGE_ORDER_NOT_REFUNDABLE);
        }
        ledger.reserveRefund(order.getUser().getId(), order.getCreditAmount());
        order.startRefund(reason);
        return order;
    }

    public CreditChargeOrder refundAndDeduct(Long id, LocalDateTime refundedAt) {
        CreditChargeOrder order = lockOrder(id);
        if (order.getStatus() != CreditChargeStatus.REFUNDING) {
            throw new BaseException(ResponseCode.CREDIT_CHARGE_ORDER_NOT_REFUNDABLE);
        }
        ledger.settleRefund(order.getUser().getId(), order.getCreditAmount(), order.getId());
        order.refund(refundedAt);
        return order;
    }

    private void requireConfirmation(CreditChargeOrder order, String paymentKey) {
        if (order.getStatus() != CreditChargeStatus.CONFIRMING || !paymentKey.equals(order.getPaymentKey())) {
            throw new BaseException(ResponseCode.ALREADY_PROCESSED_CREDIT_CHARGE_ORDER);
        }
    }

    private CreditChargeOrder lockForOwner(String orderId, Long userId) {
        return orders.findByOrderIdAndUser_IdForUpdate(orderId, userId)
                .filter(order -> order.getOrderId().equals(orderId))
                .orElseThrow(() -> new BaseException(ResponseCode.NOT_FOUND_CREDIT_CHARGE_ORDER));
    }

    private CreditChargeOrder lockOrder(Long id) {
        return orders.findByIdForUpdate(id)
                .orElseThrow(() -> new BaseException(ResponseCode.NOT_FOUND_CREDIT_CHARGE_ORDER));
    }
}
