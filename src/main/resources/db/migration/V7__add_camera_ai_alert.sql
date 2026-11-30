CREATE TABLE camera_ai_alert (
    device_id BIGINT NOT NULL,
    event_id VARCHAR(64) NOT NULL,
    event_type VARCHAR(32) NOT NULL,
    occurred_at BIGINT NOT NULL,
    active BOOLEAN NOT NULL,
    PRIMARY KEY (device_id, event_id),
    INDEX idx_camera_ai_alert_time (device_id, occurred_at),
    CONSTRAINT fk_camera_ai_alert_device FOREIGN KEY (device_id)
        REFERENCES device (device_id) ON DELETE CASCADE
);
