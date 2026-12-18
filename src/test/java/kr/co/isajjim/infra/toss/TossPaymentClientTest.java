package kr.co.isajjim.infra.toss;

import kr.co.isajjim.global.common.ResponseCode;
import kr.co.isajjim.infra.toss.domain.service.TossPaymentClient;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

class TossPaymentClientTest {
    private static final String BASE = "https://toss.example.invalid";
    private static final String PAYMENT = """
            {"paymentKey":"key","orderId":"order","totalAmount":100,"balanceAmount":100,
             "currency":"KRW","status":"DONE","approvedAt":"2026-01-01T12:00:00+09:00","extra":true}
            """;
    private MockRestServiceServer server;
    private TossPaymentClient client;

    @BeforeEach
    void setUp() {
        var builder = RestClient.builder();
        server = MockRestServiceServer.bindTo(builder).build();
        client = new TossPaymentClient(builder.build(), BASE, "test");
    }

    @DisplayName("토스 요청의 멱등 키는 주문과 작업 종류로 만든다.")
    @Test
    void tiesIdempotencyKeysToOrderAndOperation() {
        server.expect(requestTo(BASE + "/v1/payments/confirm"))
                .andExpect(header("Idempotency-Key", "confirm-order"))
                .andExpect(header("Authorization", "Basic dGVzdDo="))
                .andRespond(withSuccess(PAYMENT, MediaType.APPLICATION_JSON));
        server.expect(requestTo(BASE + "/v1/payments/key/cancel"))
                .andExpect(header("Idempotency-Key", "refund-order"))
                .andRespond(withSuccess(PAYMENT.replace("DONE", "CANCELED")
                        .replace("\"balanceAmount\":100", "\"balanceAmount\":0"), MediaType.APPLICATION_JSON));

        assertThat(client.confirm("key", "order", 100L)).isEqualTo(LocalDateTime.of(2026, 1, 1, 12, 0));
        client.cancel("key", "order", 100L, "reason");
        server.verify();
    }

    @DisplayName("토스 승인 응답의 주문, 금액, 상태가 요청과 다르면 결제 승인으로 보지 않는다.")
    @ParameterizedTest
    @CsvSource({"DONE,WAITING_FOR_DEPOSIT", "key,foreign", "order,other", "100,999", "KRW,USD",
            "2026-01-01T12:00:00+09:00,invalid"})
    void noCreditForUnverifiedPayments(String expected, String replacement) {
        server.expect(requestTo(BASE + "/v1/payments/confirm"))
                .andRespond(withSuccess(PAYMENT.replace(expected, replacement), MediaType.APPLICATION_JSON));
        assertThatThrownBy(() -> client.confirm("key", "order", 100L))
                .extracting("responseCode").isEqualTo(ResponseCode.TOSS_PAYMENT_CONFIRM_FAILED);
    }

    @DisplayName("토스 환불이 일부만 처리되면 환불 완료로 보지 않는다.")
    @Test
    void incompleteCancellationIsNotSettled() {
        server.expect(requestTo(BASE + "/v1/payments/key/cancel"))
                .andRespond(withSuccess(PAYMENT.replace("DONE", "PARTIAL_CANCELED"), MediaType.APPLICATION_JSON));
        assertThatThrownBy(() -> client.cancel("key", "order", 100L, "reason"))
                .extracting("responseCode").isEqualTo(ResponseCode.TOSS_PAYMENT_CANCEL_FAILED);
    }

    @DisplayName("토스 응답이 비어 있거나 서버 오류면 결제 승인과 환불을 실패로 처리한다.")
    @Test
    void rejectsMissingPaymentAndProviderError() {
        server.expect(requestTo(BASE + "/v1/payments/confirm")).andRespond(withNoContent());
        server.expect(requestTo(BASE + "/v1/payments/key/cancel")).andRespond(withServerError());
        assertThatThrownBy(() -> client.confirm("key", "order", 100L))
                .extracting("responseCode").isEqualTo(ResponseCode.TOSS_PAYMENT_CONFIRM_FAILED);
        assertThatThrownBy(() -> client.cancel("key", "order", 100L, "reason"))
                .extracting("responseCode").isEqualTo(ResponseCode.TOSS_PAYMENT_CANCEL_FAILED);
    }
}
