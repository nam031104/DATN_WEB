package com.chickenmonitor.ingestion.MqttHandle;

import com.chickenmonitor.dto.MqttDto.CameraAlertDto;
import com.chickenmonitor.ingestion.LiveUpdateHandler;
import com.chickenmonitor.ingestion.MqttMessageHandler;
import com.chickenmonitor.repository.DeviceRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.Map;

@Component
@RequiredArgsConstructor
public class CameraAlertHandler implements MqttMessageHandler {
    private static final Logger log = LoggerFactory.getLogger(CameraAlertHandler.class);
    private final ObjectMapper objectMapper;
    private final DeviceRepository deviceRepository;
    private final JdbcTemplate jdbc;
    private final LiveUpdateHandler liveUpdateHandler;

    @Override
    public void handle(String topic, String payload) {
        try {
            var packet = objectMapper.readValue(payload, CameraAlertDto.class);
            if (packet.deviceCode() == null || packet.eventId() == null
                    || !packet.eventId().matches("[A-Za-z0-9_-]{1,64}")
                    || !topic.equals("chickenmonitor/" + packet.deviceCode() + "/cam/alert")
                    || !("CROWDING".equals(packet.event()) || "INACTIVITY_ALERT".equals(packet.event()))) {
                return;
            }
            var device = deviceRepository.findByDeviceCodeWithOwner(packet.deviceCode()).orElse(null);
            if (device == null) return;
            var timestamp = Instant.parse(packet.timestamp());
            int inserted = jdbc.update("""
                    INSERT IGNORE INTO camera_ai_alert (device_id, event_id, event_type, occurred_at, active)
                    VALUES (?, ?, ?, ?, ?)
                    """, device.getDeviceId(), packet.eventId(), packet.event(), timestamp.toEpochMilli(), packet.active());
            if (inserted > 0 && packet.active()) {
                liveUpdateHandler.sendToUser(device.getFarm().getUser().getUsername(), Map.of(
                        "type", "camera-alert", "deviceId", device.getDeviceId(), "deviceCode",
                        packet.deviceCode(), "event", packet.event(), "timestamp", timestamp.toString()));
            }
        } catch (Exception error) {
            log.warn("Unable to process AI camera alert on {}", topic, error);
        }
    }
}
