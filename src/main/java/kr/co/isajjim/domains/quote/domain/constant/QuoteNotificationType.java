package kr.co.isajjim.domains.quote.domain.constant;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public enum QuoteNotificationType {
    REQUEST_RECEIVED(Target.PARTNER, "새 견적 요청"),
    QUOTE_SENT(Target.CUSTOMER, "견적 도착"),
    QUOTE_SELECTED(Target.PARTNER, "예약 확정"),
    QUOTE_NOT_SELECTED(Target.PARTNER, "견적 마감"),
    PRICE_CHANGE_PROPOSED(Target.CUSTOMER, "금액 변경 요청"),
    PRICE_CHANGE_ANSWERED(Target.PARTNER, "금액 변경 답변"),
    CANCELED_BY_CUSTOMER(Target.PARTNER, "이사 취소"),
    CANCELED_BY_PARTNER(Target.CUSTOMER, "이사 취소"),
    COMPLETION_REQUESTED(Target.CUSTOMER, "이사 완료 확인"),
    MOVING_COMPLETED(Target.PARTNER, "이사 완료"),
    PAYMENT_COMPLETED(Target.PARTNER, "결제 완료"),
    REFUND_COMPLETED(Target.CUSTOMER, "환불 완료"),
    SETTLEMENT_PAID(Target.PARTNER, "정산 완료");

    // 한 사람이 고객 앱과 업체 앱을 함께 쓸 수 있어, 앱이 자기 알림인지 구분하는 값.
    public enum Target { CUSTOMER, PARTNER }

    private final Target target;
    private final String title;
}
