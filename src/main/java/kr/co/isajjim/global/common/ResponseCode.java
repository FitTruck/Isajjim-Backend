package kr.co.isajjim.global.common;

import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;

@Getter
@RequiredArgsConstructor
public enum ResponseCode {

    /*    COMMON    */
    // 2xx Success
    OK(HttpStatus.OK, "OK", "요청이 성공적으로 처리되었습니다."),
    CREATED(HttpStatus.CREATED, "CREATED", "리소스가 성공적으로 생성되었습니다."),

    // 4xx Client Error
    BAD_REQUEST(HttpStatus.BAD_REQUEST, "COMMON-001", "잘못된 요청입니다."),
    INVALID_METHOD_ARGUMENT(HttpStatus.BAD_REQUEST, "COMMON-002", "올바르지 않은 요청 형식입니다."),
    DATA_INTEGRITY_VIOLATION(HttpStatus.BAD_REQUEST, "COMMON-003", "데이터 무결성 제약 조건을 위반하였습니다."),
    FORBIDDEN(HttpStatus.FORBIDDEN, "COMMON-004", "요청 리소스에 대한 접근 권한이 없습니다."),
    NOT_FOUND(HttpStatus.NOT_FOUND, "COMMON-005", "요청 리소스를 찾을 수 없습니다."),
    METHOD_NOT_ALLOWED(HttpStatus.METHOD_NOT_ALLOWED, "COMMON-006", "요청 메소드를 지원하지 않습니다."),
    TOO_MANY_REQUESTS(HttpStatus.TOO_MANY_REQUESTS, "COMMON-008", "요청이 많습니다. 잠시 후 다시 시도해주세요."),
    PAYLOAD_TOO_LARGE(HttpStatus.CONTENT_TOO_LARGE, "COMMON-009", "요청 본문 크기 제한을 초과했습니다."),

    // 5xx Server Error
    INTERNAL_SERVER_ERROR(HttpStatus.INTERNAL_SERVER_ERROR, "COMMON-007", "서버 처리 중 오류가 발생했습니다. 잠시 후 다시 시도해주세요."),
    SERVICE_UNAVAILABLE(HttpStatus.SERVICE_UNAVAILABLE, "COMMON-010", "일시적으로 서비스를 이용할 수 없습니다. 잠시 후 다시 시도해주세요."),

    /*    Security    */
    NOT_SUPPORTED_SOCIAL_PROVIDER(HttpStatus.BAD_REQUEST, "AUTH-001", "해당 소셜 로그인은 지원되지 않습니다."),
    UNAUTHORIZED(HttpStatus.UNAUTHORIZED, "AUTH-002", "인증 정보가 누락되었거나 유효하지 않습니다."),
    EXPIRED_JWT_TOKEN(HttpStatus.UNAUTHORIZED, "AUTH-003", "토큰이 만료되었습니다."),
    INVALID_JWT_TOKEN(HttpStatus.UNAUTHORIZED, "AUTH-004", "유효하지 않은 토큰입니다."),
    NEED_REGISTER(HttpStatus.UNAUTHORIZED, "AUTH-005", "회원가입이 필요한 유저입니다.(이용약관 미동의)"),
    INVALID_HEADER(HttpStatus.BAD_REQUEST, "AUTH-006", "헤더가 올바르지 않습니다."),
    INVALID_REDIRECT_URI(HttpStatus.BAD_REQUEST, "AUTH-007", "허용되지 않은 redirect_uri입니다."),

    /*    USER        */
    NOT_FOUND_USER(HttpStatus.NOT_FOUND, "USER-001", "요청 유저 ID를 찾을 수 없습니다."),


    /*    ESTIMATE    */
    NOT_FOUND_ESTIMATE(HttpStatus.NOT_FOUND, "ESTIMATE-001", "요청 견적서 ID를 찾을 수 없습니다."),


    /*    Furniture    */
    NOT_FOUND_FURNITURE(HttpStatus.NOT_FOUND, "FURNITURE-001", "요청 가구 ID를 찾을 수 없습니다."),
    INVALID_FURNITURE_ESTIMATE_ASSOCIATION(HttpStatus.BAD_REQUEST, "FURNITURE-002", "가구가 해당 견적서에 해당하지 않습니다."),


    /*    File    */
    INVALID_FILE_NAME(HttpStatus.BAD_REQUEST, "FILE-001", "파일 이름이 올바르지 않습니다. 확장자가 있는 파일 이름을 보내주세요."),
    UNSUPPORTED_FILE_TYPE(HttpStatus.BAD_REQUEST, "FILE-002", "지원하지 않는 파일 형식입니다. (jpg, jpeg, png, webp, heic, heif, gif, avif)"),
    INVALID_FILE_URL(HttpStatus.BAD_REQUEST, "FILE-003", "업로드한 파일을 확인할 수 없습니다. 다시 업로드해주세요."),

    /*    CHAT    */
    NOT_FOUND_CHAT_ROOM(HttpStatus.NOT_FOUND, "CHAT-001", "채팅방을 찾을 수 없습니다."),
    CHAT_ROOM_ACCESS_DENIED(HttpStatus.FORBIDDEN, "CHAT-002", "채팅방에 접근 권한이 없습니다."),
    CHAT_REQUIRES_QUOTE(HttpStatus.FORBIDDEN, "CHAT-003", "견적을 보낸 고객에게만 먼저 채팅할 수 있습니다."),
    CHAT_BLOCKED(HttpStatus.FORBIDDEN, "CHAT-004", "메시지를 보낼 수 없는 대화입니다."),
    DUPLICATE_CHAT_REPORT(HttpStatus.CONFLICT, "CHAT-005", "이미 신고한 대화입니다. 처리 결과를 기다려주세요."),
    NOT_FOUND_CHAT_REPORT(HttpStatus.NOT_FOUND, "CHAT-006", "신고를 찾을 수 없습니다."),
    ALREADY_RESOLVED_CHAT_REPORT(HttpStatus.CONFLICT, "CHAT-007", "이미 처리한 신고입니다."),

    /*    Partner    */
    NOT_FOUND_PARTNER_PROFILE(HttpStatus.NOT_FOUND, "PARTNER-001", "요청 파트너 신청 정보를 찾을 수 없습니다."),
    DUPLICATE_PARTNER_APPLICATION(HttpStatus.BAD_REQUEST, "PARTNER-002", "이미 파트너 신청 내역이 존재합니다."),
    INVALID_APPROVAL_STATUS(HttpStatus.BAD_REQUEST, "PARTNER-003", "승인 처리 값은 APPROVED 또는 REJECTED만 가능합니다."),
    REQUIRED_REJECTION_REASON(HttpStatus.BAD_REQUEST, "PARTNER-004", "거부 처리 시 반려 사유는 필수입니다."),
    FAMILY_MOVING_REQUIRES_REVIEW(HttpStatus.FORBIDDEN, "PARTNER-005", "가정 이사는 허가 확인이 필요합니다. 관리자에게 문의해주세요."),
    RESERVED_CLOSED_DATE(HttpStatus.CONFLICT, "PARTNER-006", "예약된 이사가 있는 날은 쉬는 날로 지정할 수 없습니다."),


    /*    Quote    */
    NOT_FOUND_QUOTE_REQUEST(HttpStatus.NOT_FOUND, "QUOTE-001", "견적 요청을 찾을 수 없습니다."),
    INCOMPLETE_ESTIMATE(HttpStatus.BAD_REQUEST, "QUOTE-002", "사진 분석이 끝난 뒤 이사 날짜, 출발지, 도착지, 트럭 수를 입력해주세요."),
    INVALID_MOVING_DATE(HttpStatus.BAD_REQUEST, "QUOTE-003", "견적은 이사 이틀 전까지 요청할 수 있습니다."),
    UNSUPPORTED_REGION(HttpStatus.BAD_REQUEST, "QUOTE-004", "주소의 시·도를 확인할 수 없습니다."),
    NO_MATCHING_PARTNER(HttpStatus.CONFLICT, "QUOTE-005", "조건에 맞는 업체가 없습니다. 날짜를 바꿔 다시 시도해주세요."),
    DUPLICATE_QUOTE_REQUEST(HttpStatus.CONFLICT, "QUOTE-006", "이미 견적을 요청한 견적서입니다."),
    QUOTE_CLOSED(HttpStatus.CONFLICT, "QUOTE-007", "견적 접수가 마감되었습니다."),
    INVALID_QUOTE_STATUS(HttpStatus.CONFLICT, "QUOTE-008", "현재 상태에서는 처리할 수 없습니다. 새로고침 후 다시 확인해주세요."),
    QUOTE_PRICE_CHANGED(HttpStatus.CONFLICT, "QUOTE-009", "금액이 바뀌었습니다. 다시 확인해주세요."),
    ESTIMATE_LOCKED(HttpStatus.CONFLICT, "QUOTE-010", "견적을 요청한 뒤에는 수정할 수 없습니다. 요청을 취소한 뒤 수정해주세요."),
    MOVING_NOT_STARTED(HttpStatus.CONFLICT, "QUOTE-011", "이사 당일부터 완료할 수 있습니다."),
    ACTIVE_RESERVATION(HttpStatus.CONFLICT, "QUOTE-012", "예약된 이사를 완료하거나 취소한 뒤 탈퇴할 수 있습니다."),
    DAILY_QUOTE_REQUEST_LIMIT(HttpStatus.TOO_MANY_REQUESTS, "QUOTE-013", "하루에 요청할 수 있는 횟수를 넘었습니다."),
    PARTNER_FULLY_BOOKED(HttpStatus.CONFLICT, "QUOTE-014", "업체가 그날 이사할 수 없게 되었습니다. 다른 업체를 선택해주세요."),
    CANCEL_PERIOD_ENDED(HttpStatus.CONFLICT, "QUOTE-015", "이사 당일부터는 업체에 취소를 요청해주세요."),
    UNFINISHED_MOVING(HttpStatus.CONFLICT, "QUOTE-016", "이사 날짜가 된 예약을 먼저 완료하거나 취소해주세요."),
    DAY_ALREADY_BOOKED(HttpStatus.CONFLICT, "QUOTE-017", "그날 이미 예약된 이사가 있어 견적을 보낼 수 없습니다."),
    DAY_CLOSED(HttpStatus.CONFLICT, "QUOTE-018", "쉬는 날로 지정한 날짜라 견적을 보낼 수 없습니다."),
    NOT_ENOUGH_TRUCKS(HttpStatus.CONFLICT, "QUOTE-019", "이 이사에 필요한 트럭이 부족해 견적을 보낼 수 없습니다."),

    // 알림
    NOT_FOUND_NOTIFICATION(HttpStatus.NOT_FOUND, "NOTIFICATION-001", "알림을 찾을 수 없습니다."),

    // 이사 비용 결제와 정산
    PAYMENT_NOT_AVAILABLE(HttpStatus.SERVICE_UNAVAILABLE, "PAYMENT-001", "아직 앱에서 결제할 수 없습니다."),
    NOT_FOUND_PAYMENT(HttpStatus.NOT_FOUND, "PAYMENT-002", "결제를 찾을 수 없습니다."),
    PAYMENT_AMOUNT_CHANGED(HttpStatus.CONFLICT, "PAYMENT-003", "결제할 금액이 바뀌었습니다. 금액을 확인하고 다시 결제해주세요."),
    PAYMENT_IN_PROGRESS(HttpStatus.CONFLICT, "PAYMENT-004", "앞선 결제를 확인하고 있습니다. 잠시 뒤 다시 시도해주세요."),
    PAYMENT_FAILED(HttpStatus.CONFLICT, "PAYMENT-005", "결제가 승인되지 않았습니다. 다시 결제해주세요."),
    PAYMENT_REQUIRED(HttpStatus.CONFLICT, "PAYMENT-006", "이사 비용을 모두 결제한 뒤 완료할 수 있습니다."),
    NOTHING_TO_PAY(HttpStatus.CONFLICT, "PAYMENT-007", "결제할 금액이 없습니다."),
    NOT_FOUND_SETTLEMENT(HttpStatus.NOT_FOUND, "SETTLEMENT-001", "정산 내역을 찾을 수 없습니다."),
    ALREADY_PAID_SETTLEMENT(HttpStatus.CONFLICT, "SETTLEMENT-002", "이미 지급한 정산입니다."),
    SETTLEMENT_ACCOUNT_REQUIRED(HttpStatus.CONFLICT, "SETTLEMENT-003", "업체의 정산 계좌를 먼저 등록해주세요."),
    UNPAID_SETTLEMENT(HttpStatus.CONFLICT, "SETTLEMENT-004", "정산을 모두 받은 뒤 탈퇴할 수 있습니다."),


    /*    Credit    */
    NOT_FOUND_CREDIT_CHARGE_ORDER(HttpStatus.NOT_FOUND, "CREDIT-001", "요청 크레딧 충전 주문을 찾을 수 없습니다."),
    ALREADY_PROCESSED_CREDIT_CHARGE_ORDER(HttpStatus.CONFLICT, "CREDIT-002", "이미 처리된 크레딧 충전 주문입니다."),
    CREDIT_CHARGE_AMOUNT_MISMATCH(HttpStatus.BAD_REQUEST, "CREDIT-003", "충전 요청 금액이 최초 요청 금액과 일치하지 않습니다."),
    INVALID_CREDIT_CHARGE_AMOUNT(HttpStatus.BAD_REQUEST, "CREDIT-004", "충전 금액은 지정된 단위의 배수여야 합니다."),
    TOSS_PAYMENT_CONFIRM_FAILED(HttpStatus.BAD_GATEWAY, "CREDIT-005", "승인 결과를 확인할 수 없습니다. 같은 주문과 결제 키로 다시 확인해주세요."),
    INSUFFICIENT_CREDIT(HttpStatus.CONFLICT, "CREDIT-006", "보유 크레딧이 부족합니다."),
    TOSS_PAYMENT_CANCEL_FAILED(HttpStatus.BAD_GATEWAY, "CREDIT-007", "환불 결과를 확인할 수 없습니다. 기존 환불 사유로 다시 확인해주세요."),
    CREDIT_CHARGE_ORDER_NOT_REFUNDABLE(HttpStatus.CONFLICT, "CREDIT-008", "환불 가능한 상태의 충전 건이 아닙니다."),
    ;

    private final HttpStatus status;
    private final String code;
    private final String message;
}
