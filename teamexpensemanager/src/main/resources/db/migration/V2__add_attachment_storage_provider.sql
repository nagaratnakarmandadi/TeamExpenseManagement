-- Track which storage provider ('local' or 's3') owns each uploaded receipt object.
-- Idempotent for MySQL 8.0 so baselining existing databases never fails on duplicate columns.
SET @col_exists := (
    SELECT COUNT(*)
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE()
      AND TABLE_NAME = 'expense_attachments71'
      AND COLUMN_NAME = 'storage_provider'
);
SET @sql := IF(
    @col_exists = 0,
    'ALTER TABLE `expense_attachments71` ADD COLUMN `storage_provider` varchar(30) NOT NULL DEFAULT ''local''',
    'SELECT 1'
);
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;
