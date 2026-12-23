package kr.co.isajjim.domains.quote.domain.constant;

// 견적 요청을 받은 업체 한 곳의 진행 상태.
public enum PartnerQuoteStatus {
    RECEIVED,
    SENT,
    DECLINED,
    SELECTED,
    COMPLETED,
    // 다른 업체가 선택됐거나, 선택되기 전에 요청이 취소된 경우
    CLOSED,
    // 예약된 뒤 취소된 경우
    CANCELED
}
