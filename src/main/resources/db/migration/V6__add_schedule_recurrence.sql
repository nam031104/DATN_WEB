ALTER TABLE `schedule`
    ADD COLUMN `execution_date` DATE NULL,
    ADD COLUMN `repeat_type` VARCHAR(10) NOT NULL DEFAULT 'DAILY';
