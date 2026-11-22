package com.chickenmonitor.dto.response;

public record SensorResponse(
        Long sensorId,
        String externalCode,
        String typeSensor,
        String name,
        Long deviceId,
        Double thresholdMin,
        Double thresholdMax,
        Double normalMin,
        Double normalMax,
        Integer alertState,
        Integer alertCooldownMinutes,
        Integer recoveryCount) {
}