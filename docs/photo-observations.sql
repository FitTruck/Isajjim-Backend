-- MySQL 8. Apply to the selected Isajjim schema before starting the new backend.
-- Each ALTER auto-commits. Older estimates have no per-photo observations.
SET @add_evidence = IF(
    EXISTS (SELECT 1 FROM information_schema.columns
            WHERE table_schema = DATABASE() AND table_name = 'furniture' AND column_name = 'evidence'),
    'SELECT 1',
    'ALTER TABLE furniture ADD COLUMN evidence TEXT NULL'
);
PREPARE add_evidence FROM @add_evidence;
EXECUTE add_evidence;
DEALLOCATE PREPARE add_evidence;

-- MODIFY replaces the column definition. Retain attributes and append the new ordinal.
SET @add_clothing = COALESCE((
    SELECT CONCAT(
        'ALTER TABLE furniture MODIFY COLUMN label ',
        LEFT(column_type, CHAR_LENGTH(column_type) - 1), ',''CLOTHING'')',
        ' CHARACTER SET ', character_set_name, ' COLLATE ', collation_name,
        IF(is_nullable = 'YES', ' NULL', ' NOT NULL'),
        IF(column_default IS NULL, '', CONCAT(' DEFAULT ', QUOTE(column_default))),
        IF(column_comment = '', '', CONCAT(' COMMENT ', QUOTE(column_comment)))
    )
    FROM information_schema.columns
    WHERE table_schema = DATABASE() AND table_name = 'furniture'
      AND column_name = 'label' AND data_type = 'enum'
      AND LOCATE('''CLOTHING''', column_type) = 0
), 'SELECT 1');
PREPARE add_clothing FROM @add_clothing;
EXECUTE add_clothing;
DEALLOCATE PREPARE add_clothing;
