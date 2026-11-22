package com.chickenmonitor.service;

import com.chickenmonitor.entity.Device;
import com.chickenmonitor.entity.Notification;
import com.chickenmonitor.entity.Sensor;
import com.chickenmonitor.repository.NotificationRepository;
import com.chickenmonitor.repository.SensorRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDateTime;

@Service
public class SensorAlertService {
    private static final Logger log = LoggerFactory.getLogger(SensorAlertService.class);
    private static final int NORMAL = 0;
    private static final int LOW = 1;
    private static final int HIGH = 2;
    private static final int REQUIRED_RECOVERY_SAMPLES = 3;

    private final SensorRepository sensors;
    private final NotificationRepository notifications;
    private final TransactionTemplate transaction;

    public SensorAlertService(SensorRepository sensors, NotificationRepository notifications,
                             PlatformTransactionManager transactionManager) {
        this.sensors = sensors;
        this.notifications = notifications;
        this.transaction = new TransactionTemplate(transactionManager);
//        this.transaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    public void check(Sensor sensor, Float value, String unit) {
        if (sensor == null || sensor.getSensorId() == null || value == null || !Float.isFinite(value)) return;
        try {
            transaction.executeWithoutResult(status ->
                    updateAlertState(sensor.getSensorId(), value.doubleValue(), unit));
        } catch (RuntimeException exception) {
            log.warn("Không thể cập nhật cảnh báo cảm biến {}", sensor.getSensorId(), exception);
        }
    }

    private void updateAlertState(Long sensorId, double value, String unit) {
        Sensor sensor = sensors.findByIdForUpdate(sensorId).orElse(null);
        if (sensor == null || !hasValidThresholds(sensor)) return;

        int state = sensor.getAlertState() == null ? NORMAL : sensor.getAlertState();
        int nextState = state;
        int recoveryCount = sensor.getRecoveryCount() == null ? 0 : sensor.getRecoveryCount();
        boolean inRecoveryRange = value >= sensor.getNormalMin() && value <= sensor.getNormalMax();

        if (state == NORMAL) {
            if (value < sensor.getThresholdMin()) {
                nextState = LOW;
            } else if (value > sensor.getThresholdMax()) {
                nextState = HIGH;
            }
            recoveryCount = 0;
        } else if (state == HIGH && value < sensor.getThresholdMin()) {
            nextState = LOW;
            recoveryCount = 0;
        } else if (state == LOW && value > sensor.getThresholdMax()) {
            nextState = HIGH;
            recoveryCount = 0;
        } else if (inRecoveryRange) {
            recoveryCount++;
            if (recoveryCount >= REQUIRED_RECOVERY_SAMPLES) {
                nextState = NORMAL;
                recoveryCount = 0;
            }
        } else {
            recoveryCount = 0;
        }

        LocalDateTime now = LocalDateTime.now();
        boolean stateChanged = nextState != state;
        boolean reminderDue = nextState != NORMAL && !stateChanged && isReminderDue(sensor, now);
        sensor.setAlertState(nextState);
        sensor.setRecoveryCount(recoveryCount);

        if (nextState == NORMAL) {
            sensor.setLastAlertAt(null);
        } else if (stateChanged || reminderDue) {
            sensor.setLastAlertAt(now);
            saveNotification(sensor, nextState, value, unit);
        }
        sensors.save(sensor);
    }

    private boolean hasValidThresholds(Sensor sensor) {
        Double thresholdMin = sensor.getThresholdMin();
        Double normalMin = sensor.getNormalMin();
        Double normalMax = sensor.getNormalMax();
        Double thresholdMax = sensor.getThresholdMax();
        return thresholdMin != null && normalMin != null && normalMax != null && thresholdMax != null
                && Double.isFinite(thresholdMin) && Double.isFinite(normalMin)
                && Double.isFinite(normalMax) && Double.isFinite(thresholdMax)
                && thresholdMin < normalMin && normalMin <= normalMax && normalMax < thresholdMax;
    }

    private boolean isReminderDue(Sensor sensor, LocalDateTime now) {
        LocalDateTime lastAlertAt = sensor.getLastAlertAt();
        int cooldownMinutes = sensor.getAlertCooldownMinutes() == null
                ? 120 : sensor.getAlertCooldownMinutes();
        return lastAlertAt == null || !now.isBefore(lastAlertAt.plusMinutes(Math.max(0, cooldownMinutes)));
    }

    private void saveNotification(Sensor sensor, int state, double value, String unit) {
        Device device = sensor.getDevice();
        if (device == null || device.getFarm() == null || device.getFarm().getUser() == null) return;

        boolean high = state == HIGH;
        String sensorName = sensor.getName() == null || sensor.getName().isBlank()
                ? sensor.getTypeSensor() : sensor.getName();
        String thresholdLabel = high ? "ngưỡng tối đa " + sensor.getThresholdMax()
                : "ngưỡng tối thiểu " + sensor.getThresholdMin();
        String message = "Cảnh báo: " + sensorName + (high ? " vượt " : " xuống dưới ")
                + thresholdLabel + (unit == null || unit.isBlank() ? "" : unit)
                + ", giá trị hiện tại " + value + (unit == null ? "" : unit)
                + ". Cảm biến: " + sensorName + " - " + device.getName() + ".";
        if (message.length() > 255) message = message.substring(0, 255);
        notifications.save(Notification.builder()
                .user(device.getFarm().getUser())
                .message(message)
                .status(0)
                .build());
    }
}
