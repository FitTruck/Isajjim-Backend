ALTER TABLE `quote_request`
    MODIFY COLUMN `canceled_by` enum('ADMIN','CUSTOMER','PARTNER','SYSTEM') DEFAULT NULL,
    ADD COLUMN `payment_due_at` datetime(6) DEFAULT NULL,
    ADD COLUMN `payment_reminded_at` datetime(6) DEFAULT NULL,
    ADD COLUMN `completion_requested_at` datetime(6) DEFAULT NULL,
    ADD COLUMN `completion_reminded_at` datetime(6) DEFAULT NULL,
    ADD COLUMN `issue_reported_at` datetime(6) DEFAULT NULL,
    ADD COLUMN `issue_detail` varchar(1000) DEFAULT NULL,
    ADD KEY `idx_quote_request_payment_due` (`status`,`payment_due_at`),
    ADD KEY `idx_quote_request_completion` (`status`,`completion_requested_at`);
