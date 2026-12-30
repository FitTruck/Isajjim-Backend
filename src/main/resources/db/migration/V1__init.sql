CREATE TABLE `chat_report` (
    `chat_report_id` bigint NOT NULL AUTO_INCREMENT,
    `created_date` datetime(6) DEFAULT NULL,
    `updated_at` datetime(6) DEFAULT NULL,
    `chat_room_id` bigint NOT NULL,
    `detail` varchar(1000) DEFAULT NULL,
    `reason` enum('ABUSE','FRAUD','OFF_APP_DEAL','OTHER','SEXUAL','SPAM') NOT NULL,
    `reported_id` bigint NOT NULL,
    `reported_role` enum('CUSTOMER','PARTNER') NOT NULL,
    `reporter_id` bigint NOT NULL,
    `resolution` varchar(1000) DEFAULT NULL,
    `resolved_at` datetime(6) DEFAULT NULL,
    `status` enum('PENDING','RESOLVED') NOT NULL,
    PRIMARY KEY (`chat_report_id`),
    KEY `idx_chat_report_room` (`chat_room_id`),
    KEY `idx_chat_report_status` (`status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `chat_room` (
    `chat_room_id` bigint NOT NULL AUTO_INCREMENT,
    `created_date` datetime(6) DEFAULT NULL,
    `updated_at` datetime(6) DEFAULT NULL,
    `blocked_by_creator` bit(1) NOT NULL DEFAULT b'0',
    `blocked_by_target` bit(1) NOT NULL DEFAULT b'0',
    `creator_id` bigint NOT NULL,
    `creator_unread_count` int NOT NULL,
    `last_message_at` datetime(6) DEFAULT NULL,
    `last_message_content` varchar(2000) DEFAULT NULL,
    `partner_id` bigint DEFAULT NULL,
    `target_id` bigint NOT NULL,
    `target_unread_count` int NOT NULL,
    PRIMARY KEY (`chat_room_id`),
    UNIQUE KEY `uk_chat_room` (`creator_id`,`target_id`),
    KEY `idx_chat_room_target` (`target_id`,`last_message_at`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `chat_message` (
    `chat_message_id` bigint NOT NULL AUTO_INCREMENT,
    `created_date` datetime(6) DEFAULT NULL,
    `updated_at` datetime(6) DEFAULT NULL,
    `content` varchar(2000) NOT NULL,
    `sender_id` bigint NOT NULL,
    `type` enum('IMAGE','TEXT') NOT NULL,
    `chat_room_id` bigint NOT NULL,
    PRIMARY KEY (`chat_message_id`),
    KEY `idx_chat_message_room_created` (`chat_room_id`,`created_date`,`chat_message_id`),
    CONSTRAINT `FKj52yap2xrm9u0721dct0tjor9` FOREIGN KEY (`chat_room_id`) REFERENCES `chat_room` (`chat_room_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `device_token` (
    `device_token_id` bigint NOT NULL AUTO_INCREMENT,
    `created_date` datetime(6) DEFAULT NULL,
    `updated_at` datetime(6) DEFAULT NULL,
    `device_type` enum('ANDROID','IOS') NOT NULL,
    `token` varchar(255) NOT NULL,
    `user_id` bigint NOT NULL,
    PRIMARY KEY (`device_token_id`),
    UNIQUE KEY `UKoaccue9kxei35rbe5thnv18ye` (`token`),
    KEY `idx_device_token_user` (`user_id`,`device_token_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `location_detail` (
    `location_detail_id` bigint NOT NULL AUTO_INCREMENT,
    `created_date` datetime(6) DEFAULT NULL,
    `updated_at` datetime(6) DEFAULT NULL,
    `address` varchar(255) DEFAULT NULL,
    `building_type` enum('APARTMENT','COMMERCIAL','HOUSE','OFFICETEL','VILLA') DEFAULT NULL,
    `detail_address` varchar(255) DEFAULT NULL,
    `duplex` bit(1) DEFAULT NULL,
    `elevator` bit(1) DEFAULT NULL,
    `floor` enum('FL_1','FL_10','FL_11','FL_12','FL_13','FL_14','FL_15','FL_16','FL_17','FL_18','FL_19','FL_2','FL_20','FL_21','FL_22','FL_23','FL_24','FL_25','FL_26','FL_27','FL_28','FL_29','FL_3','FL_30_OR_MORE','FL_4','FL_5','FL_6','FL_7','FL_8','FL_9','SEMI_BASEMENT') DEFAULT NULL,
    `ground_stair` bit(1) DEFAULT NULL,
    `ladder_truck` enum('NEED_CONFIRM','NOT_REQUIRED','REQUIRED') DEFAULT NULL,
    `parking` bit(1) DEFAULT NULL,
    `room_size` enum('BETWEEN_10_15','BETWEEN_15_20','BETWEEN_20_25','BETWEEN_25_30','BETWEEN_30_40','BETWEEN_40_50','OVER_50','UNDER_10') DEFAULT NULL,
    `room_type` enum('FIVE_PLUS','FOUR_ROOM','ONE_AND_HALF','STUDIO','THREE_ROOM','TWO_ROOM') DEFAULT NULL,
    PRIMARY KEY (`location_detail_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `quote_request` (
    `quote_request_id` bigint NOT NULL AUTO_INCREMENT,
    `created_date` datetime(6) DEFAULT NULL,
    `updated_at` datetime(6) DEFAULT NULL,
    `cancel_reason` varchar(500) DEFAULT NULL,
    `canceled_by` enum('ADMIN','CUSTOMER','PARTNER') DEFAULT NULL,
    `completed_at` datetime(6) DEFAULT NULL,
    `customer_id` bigint NOT NULL,
    `end_area` varchar(255) NOT NULL,
    `estimate_id` bigint NOT NULL,
    `expires_at` datetime(6) NOT NULL,
    `moving_date` date NOT NULL,
    `moving_scale` enum('FAMILY','SMALL') NOT NULL,
    `required_capacity_kg` int NOT NULL,
    `start_area` varchar(255) NOT NULL,
    `status` enum('CANCELED','COMPLETED','OPEN','RESERVED') NOT NULL,
    PRIMARY KEY (`quote_request_id`),
    KEY `idx_quote_request_estimate` (`estimate_id`),
    KEY `idx_quote_request_customer` (`customer_id`,`created_date`),
    KEY `idx_quote_request_moving_date` (`moving_date`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `moving_payment` (
    `moving_payment_id` bigint NOT NULL AUTO_INCREMENT,
    `created_date` datetime(6) DEFAULT NULL,
    `updated_at` datetime(6) DEFAULT NULL,
    `amount` bigint NOT NULL,
    `approved_at` datetime(6) DEFAULT NULL,
    `confirm_started_at` datetime(6) DEFAULT NULL,
    `fee_rate_basis_points` int NOT NULL,
    `order_id` varchar(64) NOT NULL,
    `payment_key` varchar(200) DEFAULT NULL,
    `quote_request_id` bigint NOT NULL,
    `refund_amount` bigint NOT NULL,
    `status` enum('CONFIRMING','DONE','FAILED','READY') NOT NULL,
    PRIMARY KEY (`moving_payment_id`),
    UNIQUE KEY `uk_moving_payment_order` (`order_id`),
    KEY `idx_moving_payment_request` (`quote_request_id`),
    KEY `idx_moving_payment_status` (`status`,`confirm_started_at`),
    CONSTRAINT `fk_moving_payment_request` FOREIGN KEY (`quote_request_id`) REFERENCES `quote_request` (`quote_request_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `moving_refund` (
    `moving_refund_id` bigint NOT NULL AUTO_INCREMENT,
    `created_date` datetime(6) DEFAULT NULL,
    `updated_at` datetime(6) DEFAULT NULL,
    `amount` bigint NOT NULL,
    `reason` varchar(200) NOT NULL,
    `refunded_at` datetime(6) DEFAULT NULL,
    `status` enum('DONE','PENDING') NOT NULL,
    `moving_payment_id` bigint NOT NULL,
    PRIMARY KEY (`moving_refund_id`),
    KEY `idx_moving_refund_payment` (`moving_payment_id`),
    KEY `idx_moving_refund_status` (`status`),
    CONSTRAINT `fk_moving_refund_payment` FOREIGN KEY (`moving_payment_id`) REFERENCES `moving_payment` (`moving_payment_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `partner_quote` (
    `partner_quote_id` bigint NOT NULL AUTO_INCREMENT,
    `created_date` datetime(6) DEFAULT NULL,
    `updated_at` datetime(6) DEFAULT NULL,
    `company_name` varchar(255) DEFAULT NULL,
    `message` varchar(2000) DEFAULT NULL,
    `partner_id` bigint NOT NULL,
    `price` bigint DEFAULT NULL,
    `proposed_price` bigint DEFAULT NULL,
    `proposed_reason` varchar(500) DEFAULT NULL,
    `sent_at` datetime(6) DEFAULT NULL,
    `status` enum('CANCELED','CLOSED','COMPLETED','DECLINED','RECEIVED','SELECTED','SENT') NOT NULL,
    `quote_request_id` bigint NOT NULL,
    PRIMARY KEY (`partner_quote_id`),
    UNIQUE KEY `uk_partner_quote` (`quote_request_id`,`partner_id`),
    KEY `idx_partner_quote_partner` (`partner_id`,`status`),
    CONSTRAINT `fk_partner_quote_request` FOREIGN KEY (`quote_request_id`) REFERENCES `quote_request` (`quote_request_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `settlement` (
    `settlement_id` bigint NOT NULL AUTO_INCREMENT,
    `created_date` datetime(6) DEFAULT NULL,
    `updated_at` datetime(6) DEFAULT NULL,
    `company_name` varchar(255) DEFAULT NULL,
    `due_date` date NOT NULL,
    `fee_amount` bigint NOT NULL,
    `paid_amount` bigint NOT NULL,
    `paid_out_at` datetime(6) DEFAULT NULL,
    `partner_id` bigint NOT NULL,
    `payout_amount` bigint NOT NULL,
    `quote_request_id` bigint NOT NULL,
    `status` enum('PAID','PENDING') NOT NULL,
    PRIMARY KEY (`settlement_id`),
    UNIQUE KEY `uk_settlement_request` (`quote_request_id`),
    KEY `idx_settlement_partner` (`partner_id`,`status`),
    KEY `idx_settlement_status` (`status`,`due_date`),
    CONSTRAINT `fk_settlement_request` FOREIGN KEY (`quote_request_id`) REFERENCES `quote_request` (`quote_request_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `settlement_account` (
    `partner_id` bigint NOT NULL,
    `created_date` datetime(6) DEFAULT NULL,
    `updated_at` datetime(6) DEFAULT NULL,
    `account_number` varchar(512) NOT NULL,
    `bank_name` varchar(50) NOT NULL,
    `holder_name` varchar(100) NOT NULL,
    PRIMARY KEY (`partner_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `user_notification` (
    `notification_id` bigint NOT NULL AUTO_INCREMENT,
    `created_date` datetime(6) DEFAULT NULL,
    `updated_at` datetime(6) DEFAULT NULL,
    `body` text NOT NULL,
    `quote_request_id` bigint DEFAULT NULL,
    `is_read` bit(1) NOT NULL,
    `recipient_id` bigint NOT NULL,
    `target` enum('CUSTOMER','PARTNER') NOT NULL,
    `title` varchar(100) NOT NULL,
    `type` varchar(50) NOT NULL,
    PRIMARY KEY (`notification_id`),
    KEY `idx_user_notification_recipient` (`recipient_id`,`target`,`notification_id`),
    KEY `idx_user_notification_created` (`created_date`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `users` (
    `user_id` bigint NOT NULL AUTO_INCREMENT,
    `created_date` datetime(6) DEFAULT NULL,
    `updated_at` datetime(6) DEFAULT NULL,
    `email` varchar(255) DEFAULT NULL,
    `name` varchar(255) DEFAULT NULL,
    `profile_image_url` varchar(255) DEFAULT NULL,
    `role` enum('ADMIN','PARTNER','USER') DEFAULT NULL,
    `social_id` varchar(255) DEFAULT NULL,
    `social_provider` enum('GOOGLE','KAKAO','NAVER') DEFAULT NULL,
    `social_refresh_token` text,
    `status` enum('ACTIVE','PENDING') DEFAULT NULL,
    PRIMARY KEY (`user_id`),
    UNIQUE KEY `uk_social` (`social_provider`,`social_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `credit_balances` (
    `credit_balance_id` bigint NOT NULL AUTO_INCREMENT,
    `created_date` datetime(6) DEFAULT NULL,
    `updated_at` datetime(6) DEFAULT NULL,
    `balance` bigint DEFAULT NULL,
    `reserved_credits` bigint NOT NULL DEFAULT '0',
    `user_id` bigint NOT NULL,
    PRIMARY KEY (`credit_balance_id`),
    UNIQUE KEY `UKjo0e5b5rax36598vlqt1nn6q7` (`user_id`),
    CONSTRAINT `FK225e1mfbv3rxleh3d6ik1p04e` FOREIGN KEY (`user_id`) REFERENCES `users` (`user_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `credit_charge_orders` (
    `credit_charge_order_id` bigint NOT NULL AUTO_INCREMENT,
    `created_date` datetime(6) DEFAULT NULL,
    `updated_at` datetime(6) DEFAULT NULL,
    `amount` bigint DEFAULT NULL,
    `approved_at` datetime(6) DEFAULT NULL,
    `credit_amount` bigint DEFAULT NULL,
    `fail_reason` text,
    `order_id` varchar(64) NOT NULL,
    `order_name` varchar(255) DEFAULT NULL,
    `payment_key` varchar(255) DEFAULT NULL,
    `refund_reason` text,
    `refunded_at` datetime(6) DEFAULT NULL,
    `status` enum('CONFIRMING','DONE','FAILED','READY','REFUNDED','REFUNDING') DEFAULT NULL,
    `toss_status` varchar(255) DEFAULT NULL,
    `user_id` bigint NOT NULL,
    PRIMARY KEY (`credit_charge_order_id`),
    UNIQUE KEY `uk_credit_charge_order_order_id` (`order_id`),
    KEY `idx_credit_charge_order_user` (`user_id`),
    CONSTRAINT `FKfm7to7h0r97mg7wesum9b37nx` FOREIGN KEY (`user_id`) REFERENCES `users` (`user_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `credit_transactions` (
    `credit_transaction_id` bigint NOT NULL AUTO_INCREMENT,
    `created_date` datetime(6) DEFAULT NULL,
    `updated_at` datetime(6) DEFAULT NULL,
    `balance_after` bigint DEFAULT NULL,
    `credit_amount` bigint DEFAULT NULL,
    `reference_id` bigint DEFAULT NULL,
    `reference_type` varchar(255) DEFAULT NULL,
    `type` enum('CHARGE','CONSUME','REFUND') DEFAULT NULL,
    `user_id` bigint NOT NULL,
    PRIMARY KEY (`credit_transaction_id`),
    KEY `idx_credit_tx_user_created` (`user_id`,`created_date`),
    CONSTRAINT `FKjl0dwyeb8wag4j40g87uhvk8d` FOREIGN KEY (`user_id`) REFERENCES `users` (`user_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `estimate` (
    `estimate_id` bigint NOT NULL AUTO_INCREMENT,
    `created_date` datetime(6) DEFAULT NULL,
    `updated_at` datetime(6) DEFAULT NULL,
    `ai_status` enum('COMPLETED','FAILED','PENDING','PROCESSING') DEFAULT NULL,
    `preferred_moving_date` date DEFAULT NULL,
    `end_location_id` bigint DEFAULT NULL,
    `start_location_id` bigint DEFAULT NULL,
    `user_id` bigint NOT NULL,
    PRIMARY KEY (`estimate_id`),
    UNIQUE KEY `UKhxu19mdla6al888anwamktaw4` (`end_location_id`),
    UNIQUE KEY `UKef2bdhs3anxvxin2xi5qte7kj` (`start_location_id`),
    KEY `idx_estimate_ai_status_created` (`ai_status`,`created_date`),
    KEY `FKnxvbod6du3i9ssj9iuvn261ll` (`user_id`),
    CONSTRAINT `FKg6nyppvomiu7x0jteamyk03mo` FOREIGN KEY (`start_location_id`) REFERENCES `location_detail` (`location_detail_id`),
    CONSTRAINT `FKns4j5lkyhru2wgu7scsh5wait` FOREIGN KEY (`end_location_id`) REFERENCES `location_detail` (`location_detail_id`),
    CONSTRAINT `FKnxvbod6du3i9ssj9iuvn261ll` FOREIGN KEY (`user_id`) REFERENCES `users` (`user_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `estimate_item` (
    `estimate_item_id` bigint NOT NULL AUTO_INCREMENT,
    `category` enum('BOX','TRUCK') DEFAULT NULL,
    `quantity` int DEFAULT NULL,
    `type` enum('BOX_5','DAN_PLASTIC_BOX_5','TRUCK_1_TON','TRUCK_2_5_TON','TRUCK_5_TON') DEFAULT NULL,
    `estimate_id` bigint DEFAULT NULL,
    PRIMARY KEY (`estimate_item_id`),
    KEY `FKkjmwvrhwjc6f99v2mlscqw46q` (`estimate_id`),
    CONSTRAINT `FKkjmwvrhwjc6f99v2mlscqw46q` FOREIGN KEY (`estimate_id`) REFERENCES `estimate` (`estimate_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `image` (
    `image_id` bigint NOT NULL AUTO_INCREMENT,
    `created_date` datetime(6) DEFAULT NULL,
    `updated_at` datetime(6) DEFAULT NULL,
    `image_url` varchar(255) DEFAULT NULL,
    `estimate_id` bigint DEFAULT NULL,
    PRIMARY KEY (`image_id`),
    KEY `FKfapk33np7h8qscqj6t2k506ls` (`estimate_id`),
    CONSTRAINT `FKfapk33np7h8qscqj6t2k506ls` FOREIGN KEY (`estimate_id`) REFERENCES `estimate` (`estimate_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `furniture` (
    `furniture_id` bigint NOT NULL AUTO_INCREMENT,
    `created_date` datetime(6) DEFAULT NULL,
    `updated_at` datetime(6) DEFAULT NULL,
    `centerx` double DEFAULT NULL,
    `centery` double DEFAULT NULL,
    `depth` double DEFAULT NULL,
    `evidence` text,
    `height` double DEFAULT NULL,
    `label` enum('AIR_CONDITIONER','ARMCHAIR','ARMOIRE','AUTOMATIC_WASHER','BATHTUB','BED','BEDSPREAD','BENCH','BLANKET','BLENDER','BOOKCASE','BUNK_BED','CABINET','CELLULAR_TELEPHONE','CHAIR','CHAISE_LONGUE','CHANDELIER','CLOCK','CLOTHING','COFFEE_MAKER','COFFEE_TABLE','COMPUTER_MONITOR','CRIB','CUPBOARD','CURTAIN','CUSHION','DECK_CHAIR','DESK','DINING_TABLE','DISHWASHER','DRAWER','DRESSER','FAN','FIGURINE','FILE_CABINET','FIREPLACE','FLOWERPOT','FOLDING_CHAIR','FOOD_PROCESSOR','FOOTSTOOL','FUTON','HEADBOARD','HEATER','HIGHCHAIR','KETTLE','KITCHEN_SINK','KITCHEN_TABLE','LAMP','LANTERN','LAPTOP_COMPUTER','LOCKER','LOVESEAT','MATTRESS','MICROWAVE_OVEN','MIRROR','OTTOMAN','OVEN','PAINTING','PIANO','PILLOW','PLANT','POSTER','PRINTER','QUILT','RECLINER','REFRIGERATOR','ROCKING_CHAIR','SCULPTURE','SEWING_MACHINE','SHELF','SINK','SOFA','SOFA_BED','SPEAKER_STERO_EQUIPMENT','STEP_STOOL','STEREO_SOUND_SYSTEM','STOOL','STOVE','SUBWOOFER','TABLE','TABLE_LAMP','TEAKETTLE','TELEPHONE','TELEVISION_SET','TOASTER','TOASTER_OVEN','TOILET','TREE','TV','VACUUM_CLEANER','VASE','WALL_CLOCK','WARDROBE','WASHBASIN','WASHER_DRYER','WATER_HEATER') DEFAULT NULL,
    `quantity` int DEFAULT NULL,
    `type` enum('BUNK_BED','CONSOLE_VANITY_TABLE','DESK_DOUBLE_PEDESTAL','DESK_NO_DRAWER','DESK_SINGLE_PEDESTAL','DIGITAL_PIANO','DOUBLE_BED','DRUM_WASHING_MACHINE','FOUR_DOOR_REFRIGERATOR','GRAND_PIANO','KING_SIZE_BED','LOW_TV_STAND','L_SHAPED_DESK','L_SHAPED_SOFA','MOVABLE_WARDROBE','QUEEN_SIZE_BED','ROLLING_OFFICE_CHAIR','ROUND_STOOL','SIDE_BY_SIDE_REFRIGERATOR','SINGLE_BED','SINGLE_SOFA','STANDARD_CHAIR','STANDING_AIR_CONDITIONER','SUPER_SINGLE_BED','SYSTEM_HANGER','THREE_SEATER_SOFA','TOP_BOTTOM_REFRIGERATOR','TOP_LOADING_WASHING_MACHINE','TV_ENTERTAINMENT_CENTER_WITH_STORAGE','TWIN_SOFA','UPRIGHT_VERTICAL_PIANO','VANITY_TABLE_WITH_ATTACHED_MIRROR','WALL_MOUNTED_AIR_CONDITIONER') DEFAULT NULL,
    `width` double DEFAULT NULL,
    `image_id` bigint NOT NULL,
    PRIMARY KEY (`furniture_id`),
    KEY `FKk47ayoow87aitelgmfyvfd6ro` (`image_id`),
    CONSTRAINT `FKk47ayoow87aitelgmfyvfd6ro` FOREIGN KEY (`image_id`) REFERENCES `image` (`image_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `partner_profiles` (
    `partner_profile_id` bigint NOT NULL AUTO_INCREMENT,
    `created_date` datetime(6) DEFAULT NULL,
    `updated_at` datetime(6) DEFAULT NULL,
    `approval_status` enum('APPROVED','PENDING','REJECTED') DEFAULT NULL,
    `business_address` varchar(255) DEFAULT NULL,
    `business_registration_image_url` varchar(255) DEFAULT NULL,
    `business_registration_number` varchar(255) DEFAULT NULL,
    `company_name` varchar(255) DEFAULT NULL,
    `contact_phone` varchar(255) DEFAULT NULL,
    `five_ton_truck_count` int DEFAULT NULL,
    `introduction` text,
    `one_ton_truck_count` int DEFAULT NULL,
    `rejection_reason` text,
    `representative_name` varchar(255) DEFAULT NULL,
    `two_point_five_ton_truck_count` int DEFAULT NULL,
    `user_id` bigint NOT NULL,
    PRIMARY KEY (`partner_profile_id`),
    UNIQUE KEY `UKndjwod8d7snj996mugb30vtv7` (`user_id`),
    UNIQUE KEY `uk_business_registration_number` (`business_registration_number`),
    CONSTRAINT `FK7r7i6kc4t5076ubn78g0jcf42` FOREIGN KEY (`user_id`) REFERENCES `users` (`user_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `partner_available_days` (
    `partner_profile_id` bigint NOT NULL,
    `day_of_week` enum('FRIDAY','MONDAY','SATURDAY','SUNDAY','THURSDAY','TUESDAY','WEDNESDAY') NOT NULL,
    PRIMARY KEY (`partner_profile_id`,`day_of_week`),
    CONSTRAINT `fk_partner_available_days_profile` FOREIGN KEY (`partner_profile_id`) REFERENCES `partner_profiles` (`partner_profile_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `partner_closed_dates` (
    `partner_profile_id` bigint NOT NULL,
    `closed_date` date NOT NULL,
    PRIMARY KEY (`partner_profile_id`,`closed_date`),
    CONSTRAINT `fk_partner_closed_dates_profile` FOREIGN KEY (`partner_profile_id`) REFERENCES `partner_profiles` (`partner_profile_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `partner_moving_scales` (
    `partner_profile_id` bigint NOT NULL,
    `moving_scale` enum('FAMILY','SMALL') NOT NULL,
    PRIMARY KEY (`partner_profile_id`,`moving_scale`),
    CONSTRAINT `fk_partner_moving_scales_profile` FOREIGN KEY (`partner_profile_id`) REFERENCES `partner_profiles` (`partner_profile_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `partner_service_regions` (
    `partner_profile_id` bigint NOT NULL,
    `region` enum('BUSAN','CHUNGBUK','CHUNGNAM','DAEGU','DAEJEON','GANGWON','GWANGJU','GYEONGBUK','GYEONGGI','GYEONGNAM','INCHEON','JEJU','JEONBUK','JEONNAM','SEJONG','SEOUL','ULSAN') NOT NULL,
    PRIMARY KEY (`partner_profile_id`,`region`),
    CONSTRAINT `fk_partner_service_regions_profile` FOREIGN KEY (`partner_profile_id`) REFERENCES `partner_profiles` (`partner_profile_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
