-- MySQL 8. 새 백엔드를 배포하기 전에 한 번 적용한다.
-- 탈퇴한 사용자에게 뒤늦게 저장되어도 실패하지 않도록 users에 FK를 걸지 않는다.
CREATE TABLE user_notification (
    notification_id BIGINT NOT NULL AUTO_INCREMENT,
    recipient_id BIGINT NOT NULL,
    target ENUM('CUSTOMER','PARTNER') NOT NULL,
    type VARCHAR(50) NOT NULL,
    title VARCHAR(100) NOT NULL,
    body TEXT NOT NULL,
    quote_request_id BIGINT NULL,
    is_read BIT NOT NULL,
    created_date DATETIME(6) NULL,
    updated_at DATETIME(6) NULL,
    PRIMARY KEY (notification_id),
    KEY idx_user_notification_recipient (recipient_id, target, notification_id),
    KEY idx_user_notification_created (created_date)
);
