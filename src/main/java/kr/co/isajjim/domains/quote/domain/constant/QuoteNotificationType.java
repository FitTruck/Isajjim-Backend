package kr.co.isajjim.domains.quote.domain.constant;

import kr.co.isajjim.domains.chat.domain.constant.PushCategory;
import kr.co.isajjim.domains.notification.domain.constant.NotificationTarget;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public enum QuoteNotificationType {
    REQUEST_RECEIVED(NotificationTarget.PARTNER, "새 견적 요청"),
    QUOTE_SENT(NotificationTarget.CUSTOMER, "견적 도착"),
    QUOTE_WITHDRAWN(NotificationTarget.CUSTOMER, "견적 철회"),
    QUOTE_UNAVAILABLE(NotificationTarget.CUSTOMER, "견적 예약 불가"),
    QUOTE_SELECTED(NotificationTarget.PARTNER, "예약 확정"),
    QUOTE_NOT_SELECTED(NotificationTarget.PARTNER, "견적 마감"),
    PRICE_CHANGE_PROPOSED(NotificationTarget.CUSTOMER, "금액 변경 요청"),
    PRICE_CHANGE_ANSWERED(NotificationTarget.PARTNER, "금액 변경 답변"),
    CANCELED_BY_CUSTOMER(NotificationTarget.PARTNER, "이사 취소"),
    CANCELED_BY_PARTNER(NotificationTarget.CUSTOMER, "이사 취소"),
    COMPLETION_REQUESTED(NotificationTarget.CUSTOMER, "이사 완료 확인"),
    PAYMENT_DUE_SOON(NotificationTarget.CUSTOMER, "결제 마감 임박"),
    AUTO_COMPLETED(NotificationTarget.CUSTOMER, "이사 자동 완료"),
    ISSUE_REPORTED(NotificationTarget.PARTNER, "고객 문제 접수"),
    MOVING_COMPLETED(NotificationTarget.PARTNER, "이사 완료"),
    PAYMENT_COMPLETED(NotificationTarget.PARTNER, "결제 완료"),
    REFUND_COMPLETED(NotificationTarget.CUSTOMER, "환불 완료"),
    SETTLEMENT_PAID(NotificationTarget.PARTNER, "정산 완료");

    private final NotificationTarget target;
    private final String title;

    /** 고객 앱의 '새로운 견적'과 '견적 요청 현황' 설정에 맞춘 구분 */
    public PushCategory getCategory() {
        return switch (this) {
            case QUOTE_SENT, PRICE_CHANGE_PROPOSED -> PushCategory.OFFER;
            default -> PushCategory.ESTIMATE;
        };
    }
}
