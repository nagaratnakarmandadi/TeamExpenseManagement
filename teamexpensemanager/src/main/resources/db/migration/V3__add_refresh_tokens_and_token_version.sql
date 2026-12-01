-- Refresh token store + per-user token_version for immediate JWT revocation on logout-all/password-change.

CREATE TABLE IF NOT EXISTS `refresh_tokens71` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `token_hash` varchar(128) NOT NULL,
  `user_id` bigint NOT NULL,
  `expires_at` datetime(6) NOT NULL,
  `revoked_at` datetime(6) DEFAULT NULL,
  `replaced_by_token_hash` varchar(128) DEFAULT NULL,
  `created_at` datetime(6) NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `UK_refresh_token_hash` (`token_hash`),
  KEY `IDX_refresh_token_user` (`user_id`),
  CONSTRAINT `FK_refresh_token_user` FOREIGN KEY (`user_id`) REFERENCES `user71` (`id`) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

SET @col_exists := (
    SELECT COUNT(*)
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE()
      AND TABLE_NAME = 'user71'
      AND COLUMN_NAME = 'token_version'
);
SET @sql := IF(
    @col_exists = 0,
    'ALTER TABLE `user71` ADD COLUMN `token_version` int NOT NULL DEFAULT 0',
    'SELECT 1'
);
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;
