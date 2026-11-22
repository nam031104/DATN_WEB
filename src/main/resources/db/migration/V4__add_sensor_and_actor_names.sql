-- Add editable display names while preserving existing type labels.
ALTER TABLE `sensor`
    ADD COLUMN `name` VARCHAR(100) NULL;

UPDATE `sensor`
SET `name` = `type_sensor`
WHERE `name` IS NULL OR TRIM(`name`) = '';

ALTER TABLE `sensor`
    MODIFY COLUMN `name` VARCHAR(100) NOT NULL;

ALTER TABLE `actor`
    ADD COLUMN `name` VARCHAR(100) NULL;

UPDATE `actor`
SET `name` = `type_actor`
WHERE `name` IS NULL OR TRIM(`name`) = '';

ALTER TABLE `actor`
    MODIFY COLUMN `name` VARCHAR(100) NOT NULL;
