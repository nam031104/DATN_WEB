package com.chickenmonitor.dto.MqttDto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

@JsonIgnoreProperties(ignoreUnknown = true)
public record CameraAlertDto(String deviceCode, @JsonProperty("event_id") String eventId,
                             String event, String timestamp, boolean active) {
}
