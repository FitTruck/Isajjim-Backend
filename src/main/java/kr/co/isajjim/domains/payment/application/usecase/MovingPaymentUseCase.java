package kr.co.isajjim.domains.payment.application.usecase;

import kr.co.isajjim.domains.payment.application.request.PaymentConfirmRequest;
import kr.co.isajjim.domains.payment.application.response.PaymentReadyResponse;
import kr.co.isajjim.domains.payment.domain.service.MovingPaymentService;
import kr.co.isajjim.domains.payment.domain.service.PaymentProcessor;
import kr.co.isajjim.domains.payment.persistence.entity.MovingPayment;
import kr.co.isajjim.global.annotation.UseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;

@UseCase
@RequiredArgsConstructor
public class MovingPaymentUseCase {

    private static final String ORDER_NAME = "이사 비용";

    @Value("${infra.toss.client-key}")
    private String clientKey;

    @Value("${payment.success-url:}")
    private String successUrl;

    @Value("${payment.fail-url:}")
    private String failUrl;

    private final MovingPaymentService movingPaymentService;
    private final PaymentProcessor paymentProcessor;

    public PaymentReadyResponse ready(Long quoteRequestId, Long customerId) {
        MovingPayment payment = movingPaymentService.ready(quoteRequestId, customerId);
        return PaymentReadyResponse.builder()
                .orderId(payment.getOrderId())
                .orderName(ORDER_NAME)
                .amount(payment.getAmount())
                .clientKey(clientKey)
                .successUrl(blankToNull(successUrl))
                .failUrl(blankToNull(failUrl))
                .build();
    }

    // 토스를 호출하는 동안 DB 연결을 잡지 않도록 트랜잭션을 걸지 않는다.
    public void confirm(Long quoteRequestId, Long customerId, PaymentConfirmRequest request) {
        paymentProcessor.confirm(movingPaymentService.startConfirmation(quoteRequestId, customerId,
                request.orderId(), request.paymentKey(), request.amount()));
    }

    private static String blankToNull(String value) {
        return value.isBlank() ? null : value;
    }
}
