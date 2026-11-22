package com.chickenmonitor.dto.request;

public record SensorAlertConfigRequest(
        Double thresholdMin,
        Double normalMin,
        Double normalMax,
        Double thresholdMax,
        Integer alertCooldownMinutes) {
}
