-- V3: Lưu lịch sử cấp thức ăn và bổ sung cấu hình/trạng thái cảnh báo cảm biến.

-- 1. Mỗi bản ghi feed tương ứng với một lần cấp thức ăn (đơn vị kg).
CREATE TABLE `feed` (
    `feed_id` BIGINT AUTO_INCREMENT PRIMARY KEY,
    `actor_id` BIGINT NOT NULL,
    `load` DECIMAL(10,3) NOT NULL,
    `created_at` TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT `fk_feed_actor` FOREIGN KEY (`actor_id`)
        REFERENCES `actor` (`actor_id`) ON DELETE CASCADE,
    CONSTRAINT `chk_feed_load_positive` CHECK (`load` > 0),
    INDEX `idx_feed_created_at` (`created_at`),
    INDEX `idx_feed_actor_created_at` (`actor_id`, `created_at`)
);

-- 2. Ngưỡng kích hoạt; ngưỡng hồi phục; trạng thái & nhắc lại cảnh báo.
-- alert_state: 0 = NORMAL, 1 = LOW, 2 = HIGH.
-- recovery_count: số mẫu liên tiếp trong vùng hồi phục (backend reset về 0
-- khi có mẫu ngoài vùng; khi đạt 3 mới chuyển về NORMAL).
ALTER TABLE `sensor`
    ADD COLUMN `threshold_min` DOUBLE NULL,
    ADD COLUMN `threshold_max` DOUBLE NULL,
    ADD COLUMN `normal_min` DOUBLE NULL,
    ADD COLUMN `normal_max` DOUBLE NULL,
    ADD COLUMN `alert_state` TINYINT NOT NULL DEFAULT 0,
    ADD COLUMN `last_alert_at` TIMESTAMP NULL DEFAULT NULL,
    ADD COLUMN `alert_cooldown_minutes` INT NOT NULL DEFAULT 120,
    ADD COLUMN `recovery_count` INT NOT NULL DEFAULT 0;

-- Việc kiểm tra thứ tự bốn ngưỡng (threshold_min < normal_min <=
-- normal_max < threshold_max) được thực hiện ở backend để hỗ trợ cả các
-- cảm biến chưa cấu hình đủ ngưỡng (NULL).
-- Chỉ ghi notification khi vào LOW/HIGH, chuyển LOW <-> HIGH, hoặc đến
-- hạn nhắc lại 120 phút. Kiểm tra và cập nhật trạng thái trong transaction
-- có khóa dòng để không tạo cảnh báo trùng khi nhiều mẫu đến cùng lúc.
