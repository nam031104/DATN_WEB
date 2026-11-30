package com.chickenmonitor.dto.MqttDto;

public record CameraReplyDto(String deviceCode, String requestId, String nodeId) {
    public CameraReplyDto(String deviceCode, String requestId) {
        this(deviceCode, requestId, null);
    }
}
