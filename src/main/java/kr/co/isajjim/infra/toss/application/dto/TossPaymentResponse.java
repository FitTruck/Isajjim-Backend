package kr.co.isajjim.infra.toss.application.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

@JsonIgnoreProperties(ignoreUnknown = true)
public record TossPaymentResponse(
        String paymentKey,
        String orderId,
        Long totalAmount,
        Long balanceAmount,
        String currency,
        String status,
        String approvedAt
) {
    public boolean matches(String key, String id, Long amount) {
        return key.equals(paymentKey) && id.equals(orderId) && amount.equals(totalAmount) && "KRW".equals(currency);
    }
}
