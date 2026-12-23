-- MySQL 8 기존 DB에 새 백엔드 배포 전 한 번 적용한다. DDL은 각 문장마다 자동 커밋된다.
-- 기존 업체의 트럭 수는 NULL, 나머지 항목은 빈 값으로 남는다.
ALTER TABLE partner_profiles
    ADD COLUMN one_ton_truck_count INT NULL,
    ADD COLUMN two_point_five_ton_truck_count INT NULL,
    ADD COLUMN five_ton_truck_count INT NULL;

CREATE TABLE partner_moving_scales (
    partner_profile_id BIGINT NOT NULL,
    moving_scale ENUM('FAMILY','SMALL') NOT NULL,
    PRIMARY KEY (partner_profile_id, moving_scale),
    CONSTRAINT fk_partner_moving_scales_profile
        FOREIGN KEY (partner_profile_id) REFERENCES partner_profiles (partner_profile_id)
);

CREATE TABLE partner_service_regions (
    partner_profile_id BIGINT NOT NULL,
    region ENUM('BUSAN','CHUNGBUK','CHUNGNAM','DAEGU','DAEJEON','GANGWON','GWANGJU','GYEONGBUK','GYEONGGI',
                'GYEONGNAM','INCHEON','JEJU','JEONBUK','JEONNAM','SEJONG','SEOUL','ULSAN') NOT NULL,
    PRIMARY KEY (partner_profile_id, region),
    CONSTRAINT fk_partner_service_regions_profile
        FOREIGN KEY (partner_profile_id) REFERENCES partner_profiles (partner_profile_id)
);

CREATE TABLE partner_available_days (
    partner_profile_id BIGINT NOT NULL,
    day_of_week ENUM('FRIDAY','MONDAY','SATURDAY','SUNDAY','THURSDAY','TUESDAY','WEDNESDAY') NOT NULL,
    PRIMARY KEY (partner_profile_id, day_of_week),
    CONSTRAINT fk_partner_available_days_profile
        FOREIGN KEY (partner_profile_id) REFERENCES partner_profiles (partner_profile_id)
);

CREATE TABLE partner_closed_dates (
    partner_profile_id BIGINT NOT NULL,
    closed_date DATE NOT NULL,
    PRIMARY KEY (partner_profile_id, closed_date),
    CONSTRAINT fk_partner_closed_dates_profile
        FOREIGN KEY (partner_profile_id) REFERENCES partner_profiles (partner_profile_id)
);

-- 견적 요청. 탈퇴 후에도 거래 기록이 남도록 users와 estimate에 FK를 걸지 않는다.
CREATE TABLE quote_request (
    quote_request_id BIGINT NOT NULL AUTO_INCREMENT,
    estimate_id BIGINT NOT NULL,
    customer_id BIGINT NOT NULL,
    status ENUM('CANCELED','COMPLETED','OPEN','RESERVED') NOT NULL,
    moving_date DATE NOT NULL,
    moving_scale ENUM('FAMILY','SMALL') NOT NULL,
    start_area VARCHAR(255) NOT NULL,
    end_area VARCHAR(255) NOT NULL,
    required_capacity_kg INT NOT NULL,
    expires_at DATETIME(6) NOT NULL,
    completed_at DATETIME(6) NULL,
    canceled_by ENUM('ADMIN','CUSTOMER','PARTNER') NULL,
    cancel_reason VARCHAR(500) NULL,
    created_date DATETIME(6) NULL,
    updated_at DATETIME(6) NULL,
    PRIMARY KEY (quote_request_id),
    KEY idx_quote_request_estimate (estimate_id),
    KEY idx_quote_request_customer (customer_id, created_date),
    KEY idx_quote_request_moving_date (moving_date)
);

CREATE TABLE partner_quote (
    partner_quote_id BIGINT NOT NULL AUTO_INCREMENT,
    quote_request_id BIGINT NOT NULL,
    partner_id BIGINT NOT NULL,
    company_name VARCHAR(255) NULL,
    status ENUM('CANCELED','CLOSED','COMPLETED','DECLINED','RECEIVED','SELECTED','SENT') NOT NULL,
    price BIGINT NULL,
    message VARCHAR(2000) NULL,
    sent_at DATETIME(6) NULL,
    proposed_price BIGINT NULL,
    proposed_reason VARCHAR(500) NULL,
    created_date DATETIME(6) NULL,
    updated_at DATETIME(6) NULL,
    PRIMARY KEY (partner_quote_id),
    UNIQUE KEY uk_partner_quote (quote_request_id, partner_id),
    KEY idx_partner_quote_partner (partner_id, status),
    CONSTRAINT fk_partner_quote_request
        FOREIGN KEY (quote_request_id) REFERENCES quote_request (quote_request_id)
);

-- 이사 비용 결제, 환불, 정산. 탈퇴 후에도 거래 기록이 남도록 users에 FK를 걸지 않는다.
CREATE TABLE moving_payment (
    moving_payment_id BIGINT NOT NULL AUTO_INCREMENT,
    quote_request_id BIGINT NOT NULL,
    order_id VARCHAR(64) NOT NULL,
    amount BIGINT NOT NULL,
    fee_rate_basis_points INT NOT NULL,
    status ENUM('CONFIRMING','DONE','FAILED','READY') NOT NULL,
    payment_key VARCHAR(200) NULL,
    confirm_started_at DATETIME(6) NULL,
    approved_at DATETIME(6) NULL,
    refund_amount BIGINT NOT NULL,
    created_date DATETIME(6) NULL,
    updated_at DATETIME(6) NULL,
    PRIMARY KEY (moving_payment_id),
    UNIQUE KEY uk_moving_payment_order (order_id),
    KEY idx_moving_payment_request (quote_request_id),
    KEY idx_moving_payment_status (status, confirm_started_at),
    CONSTRAINT fk_moving_payment_request
        FOREIGN KEY (quote_request_id) REFERENCES quote_request (quote_request_id)
);

CREATE TABLE moving_refund (
    moving_refund_id BIGINT NOT NULL AUTO_INCREMENT,
    moving_payment_id BIGINT NOT NULL,
    amount BIGINT NOT NULL,
    reason VARCHAR(200) NOT NULL,
    status ENUM('DONE','PENDING') NOT NULL,
    refunded_at DATETIME(6) NULL,
    created_date DATETIME(6) NULL,
    updated_at DATETIME(6) NULL,
    PRIMARY KEY (moving_refund_id),
    KEY idx_moving_refund_payment (moving_payment_id),
    KEY idx_moving_refund_status (status),
    CONSTRAINT fk_moving_refund_payment
        FOREIGN KEY (moving_payment_id) REFERENCES moving_payment (moving_payment_id)
);

CREATE TABLE settlement (
    settlement_id BIGINT NOT NULL AUTO_INCREMENT,
    quote_request_id BIGINT NOT NULL,
    partner_id BIGINT NOT NULL,
    company_name VARCHAR(255) NULL,
    paid_amount BIGINT NOT NULL,
    fee_amount BIGINT NOT NULL,
    payout_amount BIGINT NOT NULL,
    status ENUM('PAID','PENDING') NOT NULL,
    due_date DATE NOT NULL,
    paid_out_at DATETIME(6) NULL,
    created_date DATETIME(6) NULL,
    updated_at DATETIME(6) NULL,
    PRIMARY KEY (settlement_id),
    UNIQUE KEY uk_settlement_request (quote_request_id),
    KEY idx_settlement_partner (partner_id, status),
    KEY idx_settlement_status (status, due_date),
    CONSTRAINT fk_settlement_request
        FOREIGN KEY (quote_request_id) REFERENCES quote_request (quote_request_id)
);

CREATE TABLE settlement_account (
    partner_id BIGINT NOT NULL,
    bank_name VARCHAR(50) NOT NULL,
    account_number VARCHAR(512) NOT NULL,
    holder_name VARCHAR(100) NOT NULL,
    created_date DATETIME(6) NULL,
    updated_at DATETIME(6) NULL,
    PRIMARY KEY (partner_id)
);

-- 채팅방의 업체 쪽 참여자. 업체와 고객의 대화가 아니면 NULL이다.
ALTER TABLE chat_room
    ADD COLUMN partner_id BIGINT NULL,
    ADD COLUMN blocked_by_creator BIT NOT NULL DEFAULT b'0',
    ADD COLUMN blocked_by_target BIT NOT NULL DEFAULT b'0';

-- 기존 채팅방은 승인된 업체를 업체 쪽으로 본다. 둘 다 업체이면 문의를 받은 쪽이다.
UPDATE chat_room r
    LEFT JOIN partner_profiles t ON t.user_id = r.target_id AND t.approval_status = 'APPROVED'
    LEFT JOIN partner_profiles c ON c.user_id = r.creator_id AND c.approval_status = 'APPROVED'
SET r.partner_id = COALESCE(t.user_id, c.user_id);

-- 채팅 신고. 탈퇴 후에도 기록이 남도록 users에 FK를 걸지 않는다.
CREATE TABLE chat_report (
    chat_report_id BIGINT NOT NULL AUTO_INCREMENT,
    chat_room_id BIGINT NOT NULL,
    reporter_id BIGINT NOT NULL,
    reported_id BIGINT NOT NULL,
    reported_role ENUM('CUSTOMER','PARTNER') NOT NULL,
    reason ENUM('ABUSE','FRAUD','OFF_APP_DEAL','OTHER','SEXUAL','SPAM') NOT NULL,
    detail VARCHAR(1000) NULL,
    status ENUM('PENDING','RESOLVED') NOT NULL,
    resolution VARCHAR(1000) NULL,
    resolved_at DATETIME(6) NULL,
    created_date DATETIME(6) NULL,
    updated_at DATETIME(6) NULL,
    PRIMARY KEY (chat_report_id),
    KEY idx_chat_report_room (chat_room_id),
    KEY idx_chat_report_status (status)
);
