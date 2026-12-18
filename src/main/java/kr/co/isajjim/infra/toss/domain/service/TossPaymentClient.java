package kr.co.isajjim.infra.toss.domain.service;

import kr.co.isajjim.global.common.ResponseCode;
import kr.co.isajjim.global.exception.BaseException;
import kr.co.isajjim.global.utils.SecureEndpoint;
import kr.co.isajjim.infra.toss.application.dto.TossCancelRequest;
import kr.co.isajjim.infra.toss.application.dto.TossConfirmRequest;
import kr.co.isajjim.infra.toss.application.dto.TossPaymentResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.format.DateTimeParseException;

@Slf4j
@Service
public class TossPaymentClient {

    private final RestClient client;

    public TossPaymentClient(RestClient restClient,
                             @Value("${infra.toss.base-url}") String baseUrl,
                             @Value("${infra.toss.secret-key}") String secretKey) {
        this.client = restClient.mutate()
                .baseUrl(SecureEndpoint.requireHttps(baseUrl))
                .defaultHeaders(headers -> headers.setBasicAuth(secretKey, ""))
                .build();
    }

    public LocalDateTime confirm(String paymentKey, String orderId, Long amount) {
        TossPaymentResponse payment = execute(client.post()
                        .uri("/v1/payments/confirm")
                        .header("Idempotency-Key", "confirm-" + orderId)
                        .body(new TossConfirmRequest(paymentKey, orderId, amount)),
                ResponseCode.TOSS_PAYMENT_CONFIRM_FAILED);
        if (!payment.matches(paymentKey, orderId, amount) || !"DONE".equals(payment.status())
                || !amount.equals(payment.balanceAmount()) || payment.approvedAt() == null) {
            throw new BaseException(ResponseCode.TOSS_PAYMENT_CONFIRM_FAILED);
        }
        try {
            return OffsetDateTime.parse(payment.approvedAt()).toLocalDateTime();
        } catch (DateTimeParseException e) {
            throw new BaseException(ResponseCode.TOSS_PAYMENT_CONFIRM_FAILED);
        }
    }

    public void cancel(String paymentKey, String orderId, Long amount, String reason) {
        TossPaymentResponse payment = execute(client.post()
                        .uri("/v1/payments/{paymentKey}/cancel", paymentKey)
                        .header("Idempotency-Key", "refund-" + orderId)
                        .body(new TossCancelRequest(reason)),
                ResponseCode.TOSS_PAYMENT_CANCEL_FAILED);
        if (!payment.matches(paymentKey, orderId, amount) || !"CANCELED".equals(payment.status())
                || !Long.valueOf(0).equals(payment.balanceAmount())) {
            throw new BaseException(ResponseCode.TOSS_PAYMENT_CANCEL_FAILED);
        }
    }

    private TossPaymentResponse execute(RestClient.RequestHeadersSpec<?> request, ResponseCode failure) {
        try {
            TossPaymentResponse payment = request.retrieve()
                    .onStatus(status -> !status.is2xxSuccessful(), (req, res) -> {
                        log.warn("Toss 결제 처리 실패. status={}", res.getStatusCode());
                        throw new BaseException(failure);
                    })
                    .body(TossPaymentResponse.class);
            if (payment == null) {
                throw new BaseException(failure);
            }
            return payment;
        } catch (RestClientException e) {
            log.warn("Toss 응답을 확인할 수 없습니다. type={}", e.getClass().getSimpleName());
            throw new BaseException(failure);
        }
    }
}
