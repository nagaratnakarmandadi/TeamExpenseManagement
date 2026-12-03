-- V4: Multi-currency FX, recurring expenses, and OAuth2 SSO identity fields.

SET @org_curr_exists := (
    SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'organizations71' AND COLUMN_NAME = 'base_currency'
);
SET @sql_org := IF(@org_curr_exists = 0,
    'ALTER TABLE `organizations71` ADD COLUMN `base_currency` varchar(3) NOT NULL DEFAULT ''INR''',
    'SELECT 1');
PREPARE s1 FROM @sql_org; EXECUTE s1; DEALLOCATE PREPARE s1;

SET @exp_curr_exists := (
    SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'expenses71' AND COLUMN_NAME = 'currency'
);
SET @sql_exp_curr := IF(@exp_curr_exists = 0,
    'ALTER TABLE `expenses71` ADD COLUMN `currency` varchar(3) NOT NULL DEFAULT ''INR''',
    'SELECT 1');
PREPARE s2 FROM @sql_exp_curr; EXECUTE s2; DEALLOCATE PREPARE s2;

SET @exp_orig_exists := (
    SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'expenses71' AND COLUMN_NAME = 'original_amount'
);
SET @sql_exp_orig := IF(@exp_orig_exists = 0,
    'ALTER TABLE `expenses71` ADD COLUMN `original_amount` decimal(10,2) DEFAULT NULL',
    'SELECT 1');
PREPARE s3 FROM @sql_exp_orig; EXECUTE s3; DEALLOCATE PREPARE s3;

SET @exp_fx_exists := (
    SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'expenses71' AND COLUMN_NAME = 'exchange_rate'
);
SET @sql_exp_fx := IF(@exp_fx_exists = 0,
    'ALTER TABLE `expenses71` ADD COLUMN `exchange_rate` decimal(12,6) DEFAULT NULL',
    'SELECT 1');
PREPARE s4 FROM @sql_exp_fx; EXECUTE s4; DEALLOCATE PREPARE s4;

SET @usr_prov_exists := (
    SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'user71' AND COLUMN_NAME = 'auth_provider'
);
SET @sql_usr_prov := IF(@usr_prov_exists = 0,
    'ALTER TABLE `user71` ADD COLUMN `auth_provider` varchar(30) NOT NULL DEFAULT ''LOCAL''',
    'SELECT 1');
PREPARE s5 FROM @sql_usr_prov; EXECUTE s5; DEALLOCATE PREPARE s5;

SET @usr_sub_exists := (
    SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'user71' AND COLUMN_NAME = 'provider_subject_id'
);
SET @sql_usr_sub := IF(@usr_sub_exists = 0,
    'ALTER TABLE `user71` ADD COLUMN `provider_subject_id` varchar(128) DEFAULT NULL',
    'SELECT 1');
PREPARE s6 FROM @sql_usr_sub; EXECUTE s6; DEALLOCATE PREPARE s6;

CREATE TABLE IF NOT EXISTS `recurring_expenses71` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `description` varchar(255) NOT NULL,
  `amount` decimal(10,2) NOT NULL,
  `currency` varchar(3) NOT NULL DEFAULT 'INR',
  `category` varchar(100) NOT NULL,
  `frequency` enum('DAILY','WEEKLY','MONTHLY','YEARLY') NOT NULL,
  `next_run_date` date NOT NULL,
  `last_run_date` date DEFAULT NULL,
  `active` bit(1) NOT NULL DEFAULT b'1',
  `vendor_name` varchar(150) DEFAULT NULL,
  `split_type` enum('EQUAL','EXACT','PERCENTAGE') NOT NULL DEFAULT 'EQUAL',
  `event_id` bigint NOT NULL,
  `paid_by` bigint NOT NULL,
  `created_at` datetime(6) NOT NULL,
  PRIMARY KEY (`id`),
  KEY `IDX_recurring_next_run` (`active`, `next_run_date`),
  KEY `FK_recurring_event` (`event_id`),
  KEY `FK_recurring_paid_by` (`paid_by`),
  CONSTRAINT `FK_recurring_event` FOREIGN KEY (`event_id`) REFERENCES `event71` (`id`) ON DELETE CASCADE,
  CONSTRAINT `FK_recurring_paid_by` FOREIGN KEY (`paid_by`) REFERENCES `user71` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
