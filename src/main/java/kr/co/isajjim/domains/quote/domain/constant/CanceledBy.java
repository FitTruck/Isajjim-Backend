package kr.co.isajjim.domains.quote.domain.constant;

public enum CanceledBy {
    CUSTOMER,
    PARTNER,
    ADMIN,
    // 결제 기한이 지나 자동으로 취소됨
    SYSTEM
}
