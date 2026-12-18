-- be80050에서 생성한 MySQL 8 테이블에 배포 전 한 번 적용한다.
-- 기존 enum 값의 순서를 유지한다. DDL은 각 문장마다 자동 커밋된다.
ALTER TABLE credit_balances
    ADD COLUMN reserved_credits BIGINT NOT NULL DEFAULT 0;

ALTER TABLE credit_charge_orders
    MODIFY COLUMN status ENUM('DONE','FAILED','READY','REFUNDED','CONFIRMING','REFUNDING') NULL;

ALTER TABLE users
    MODIFY COLUMN social_refresh_token TEXT NULL;

CREATE INDEX idx_chat_message_room_created ON chat_message (chat_room_id, created_date, chat_message_id);
CREATE INDEX idx_chat_room_target ON chat_room (target_id, last_message_at);
CREATE INDEX idx_device_token_user ON device_token (user_id, device_token_id);
CREATE INDEX idx_estimate_ai_status_created ON estimate (ai_status, created_date);
