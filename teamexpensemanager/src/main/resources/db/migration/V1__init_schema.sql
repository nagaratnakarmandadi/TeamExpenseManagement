-- TeamExpenseManager Baseline Schema (V1)
-- Matches the production MySQL 8.0 entity model with idempotent table creation
-- so Flyway can initialize fresh databases and baseline existing schemas safely.

CREATE TABLE IF NOT EXISTS `organizations71` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `created_at` datetime(6) NOT NULL,
  `gstin` varchar(20) DEFAULT NULL,
  `invite_code` varchar(32) NOT NULL,
  `name` varchar(150) NOT NULL,
  `slug` varchar(160) NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `UKqvvut2t3r4schsi0md2829acx` (`invite_code`),
  UNIQUE KEY `UKnx0cnjokefqrecd50iaqgeh9d` (`slug`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE IF NOT EXISTS `user71` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `email` varchar(255) NOT NULL,
  `name` varchar(255) NOT NULL,
  `password` varchar(255) DEFAULT NULL,
  `role` enum('ADMIN','MANAGER','MEMBER','VIEWER') DEFAULT NULL,
  `department` varchar(100) DEFAULT NULL,
  `phone` varchar(30) DEFAULT NULL,
  `upi_id` varchar(120) DEFAULT NULL,
  `organization_id` bigint DEFAULT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `UK9cj85qjxj9v4ebwlk6xe7kx7f` (`email`),
  KEY `FKpb6wb7hulyoim849jgl6yapjq` (`organization_id`),
  CONSTRAINT `FKpb6wb7hulyoim849jgl6yapjq` FOREIGN KEY (`organization_id`) REFERENCES `organizations71` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE IF NOT EXISTS `event71` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `event_name` varchar(255) NOT NULL,
  `location` varchar(255) NOT NULL,
  `budget` decimal(12,2) DEFAULT NULL,
  `description` varchar(500) DEFAULT NULL,
  `end_date` date DEFAULT NULL,
  `event_type` enum('DEPARTMENT','DINNER','HOUSEHOLD','OFFSITE','OTHER','TEAM_PROJECT','TRIP') DEFAULT NULL,
  `start_date` date DEFAULT NULL,
  `status` enum('ACTIVE','ARCHIVED','COMPLETED','DRAFT') DEFAULT NULL,
  `created_by` bigint DEFAULT NULL,
  `organization_id` bigint DEFAULT NULL,
  PRIMARY KEY (`id`),
  KEY `FKkqeil2g3rkx0um1d91wffr2qm` (`created_by`),
  KEY `FKd4vb64v0kuw4xayi9uoxjjv06` (`organization_id`),
  CONSTRAINT `FKd4vb64v0kuw4xayi9uoxjjv06` FOREIGN KEY (`organization_id`) REFERENCES `organizations71` (`id`),
  CONSTRAINT `FKkqeil2g3rkx0um1d91wffr2qm` FOREIGN KEY (`created_by`) REFERENCES `user71` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE IF NOT EXISTS `event_members` (
  `user_id` bigint NOT NULL,
  `event_id` bigint NOT NULL,
  PRIMARY KEY (`user_id`,`event_id`),
  KEY `FK9hwq6osgar4eawtb1b4no2df8` (`event_id`),
  CONSTRAINT `FK49dddyi34fa6scjhmf06jddwu` FOREIGN KEY (`user_id`) REFERENCES `user71` (`id`),
  CONSTRAINT `FK9hwq6osgar4eawtb1b4no2df8` FOREIGN KEY (`event_id`) REFERENCES `event71` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE IF NOT EXISTS `expenses71` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `amount` decimal(10,2) NOT NULL,
  `category` varchar(255) NOT NULL,
  `description` varchar(255) NOT NULL,
  `expense_date` date NOT NULL,
  `event_id` bigint NOT NULL,
  `paid_by` bigint NOT NULL,
  `split_type` enum('EQUAL','EXACT','PERCENTAGE') DEFAULT NULL,
  `approval_status` enum('APPROVED','PENDING','REJECTED') DEFAULT NULL,
  `approved_at` datetime(6) DEFAULT NULL,
  `gstin` varchar(20) DEFAULT NULL,
  `invoice_number` varchar(80) DEFAULT NULL,
  `is_reimbursable` bit(1) DEFAULT NULL,
  `rejection_reason` varchar(300) DEFAULT NULL,
  `vendor_name` varchar(150) DEFAULT NULL,
  `approved_by` bigint DEFAULT NULL,
  PRIMARY KEY (`id`),
  KEY `FK9777m9833ofpqe0exmesboe1r` (`event_id`),
  KEY `FKah7y09x33ac6q8lq1insiqevj` (`paid_by`),
  KEY `FK4jrq06c3042ant1q2gn42fa7a` (`approved_by`),
  CONSTRAINT `FK4jrq06c3042ant1q2gn42fa7a` FOREIGN KEY (`approved_by`) REFERENCES `user71` (`id`),
  CONSTRAINT `FK9777m9833ofpqe0exmesboe1r` FOREIGN KEY (`event_id`) REFERENCES `event71` (`id`),
  CONSTRAINT `FKah7y09x33ac6q8lq1insiqevj` FOREIGN KEY (`paid_by`) REFERENCES `user71` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE IF NOT EXISTS `expense_splits71` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `allocated_amount` decimal(10,2) NOT NULL,
  `percentage` decimal(5,2) DEFAULT NULL,
  `split_type` enum('EQUAL','EXACT','PERCENTAGE') NOT NULL,
  `expense_id` bigint NOT NULL,
  `user_id` bigint NOT NULL,
  PRIMARY KEY (`id`),
  KEY `FKl87ed3h46bg5ifiwwc2ug81a2` (`expense_id`),
  KEY `FK3ddi1fvyrak890kaox2fnmp6y` (`user_id`),
  CONSTRAINT `FK3ddi1fvyrak890kaox2fnmp6y` FOREIGN KEY (`user_id`) REFERENCES `user71` (`id`),
  CONSTRAINT `FKl87ed3h46bg5ifiwwc2ug81a2` FOREIGN KEY (`expense_id`) REFERENCES `expenses71` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE IF NOT EXISTS `expense_attachments71` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `content_type` varchar(255) NOT NULL,
  `file_name` varchar(255) NOT NULL,
  `file_size` bigint NOT NULL,
  `storage_path` varchar(255) NOT NULL,
  `uploaded_at` datetime(6) NOT NULL,
  `expense_id` bigint NOT NULL,
  `uploaded_by` bigint DEFAULT NULL,
  PRIMARY KEY (`id`),
  KEY `FKqlriq2bii2ttqq711qwgibcwq` (`expense_id`),
  KEY `FK9qa7ivwwjju967t9n4nulav1y` (`uploaded_by`),
  CONSTRAINT `FK9qa7ivwwjju967t9n4nulav1y` FOREIGN KEY (`uploaded_by`) REFERENCES `user71` (`id`),
  CONSTRAINT `FKqlriq2bii2ttqq711qwgibcwq` FOREIGN KEY (`expense_id`) REFERENCES `expenses71` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE IF NOT EXISTS `settlements71` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `amount` decimal(10,2) NOT NULL,
  `notes` varchar(255) DEFAULT NULL,
  `payment_method` varchar(255) NOT NULL,
  `settled_at` datetime(6) NOT NULL,
  `transaction_ref` varchar(255) DEFAULT NULL,
  `event_id` bigint NOT NULL,
  `payee_id` bigint NOT NULL,
  `payer_id` bigint NOT NULL,
  PRIMARY KEY (`id`),
  KEY `FKkp6gyqc6884m0tloeamo8n7mb` (`event_id`),
  KEY `FK4l5eh312adin0r6unin983y3b` (`payee_id`),
  KEY `FKkhrj566882wiuth0en90cbxo3` (`payer_id`),
  CONSTRAINT `FK4l5eh312adin0r6unin983y3b` FOREIGN KEY (`payee_id`) REFERENCES `user71` (`id`),
  CONSTRAINT `FKkhrj566882wiuth0en90cbxo3` FOREIGN KEY (`payer_id`) REFERENCES `user71` (`id`),
  CONSTRAINT `FKkp6gyqc6884m0tloeamo8n7mb` FOREIGN KEY (`event_id`) REFERENCES `event71` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE IF NOT EXISTS `event_invitations71` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `created_at` datetime(6) NOT NULL,
  `invited_email` varchar(255) NOT NULL,
  `message` varchar(300) DEFAULT NULL,
  `responded_at` datetime(6) DEFAULT NULL,
  `status` enum('ACCEPTED','DECLINED','PENDING') NOT NULL,
  `token` varchar(64) NOT NULL,
  `event_id` bigint NOT NULL,
  `invited_by` bigint DEFAULT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `UK4btvbghcs4kltxhy3r6anutv2` (`token`),
  KEY `FKn0cjg2wncy9iw9w11tqsxs8gp` (`event_id`),
  KEY `FK5b0w22ewbgm5sq2ouctsvgeid` (`invited_by`),
  CONSTRAINT `FK5b0w22ewbgm5sq2ouctsvgeid` FOREIGN KEY (`invited_by`) REFERENCES `user71` (`id`),
  CONSTRAINT `FKn0cjg2wncy9iw9w11tqsxs8gp` FOREIGN KEY (`event_id`) REFERENCES `event71` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE IF NOT EXISTS `audit_logs71` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `action` varchar(40) NOT NULL,
  `actor_email` varchar(150) DEFAULT NULL,
  `actor_name` varchar(120) DEFAULT NULL,
  `created_at` datetime(6) NOT NULL,
  `entity_id` bigint DEFAULT NULL,
  `entity_type` varchar(40) NOT NULL,
  `event_id` bigint DEFAULT NULL,
  `summary` varchar(500) NOT NULL,
  PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
