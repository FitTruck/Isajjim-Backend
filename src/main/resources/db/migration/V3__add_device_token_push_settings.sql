ALTER TABLE `device_token`
    ADD COLUMN `chat_enabled` bit(1) NOT NULL DEFAULT b'1',
    ADD COLUMN `offer_enabled` bit(1) NOT NULL DEFAULT b'1',
    ADD COLUMN `estimate_enabled` bit(1) NOT NULL DEFAULT b'1';
