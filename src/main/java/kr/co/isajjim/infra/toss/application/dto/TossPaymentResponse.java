package kr.co.isajjim.infra.toss.application.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import kr.co.isajjim.global.common.ResponseCode;
import kr.co.isajjim.global.exception.BaseException;

import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.format.DateTimeParseException;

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

    public LocalDateTime approvedTime() {
        if (approvedAt == null) {
            throw new BaseException(ResponseCode.TOSS_PAYMENT_CONFIRM_FAILED);
        }
        try {
            return OffsetDateTime.parse(approvedAt).toLocalDateTime();
        } catch (DateTimeParseException e) {
            throw new BaseException(ResponseCode.TOSS_PAYMENT_CONFIRM_FAILED);
        }
    }
}
