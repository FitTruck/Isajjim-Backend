ALTER TABLE `users`
    MODIFY COLUMN `social_provider` enum('GOOGLE','KAKAO','NAVER','APPLE') DEFAULT NULL;
