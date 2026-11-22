package com.chickenmonitor.dto.MqttDto;

import com.fasterxml.jackson.annotation.JsonAlias;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.math.BigDecimal;

public record FeedDto(
        String idDevice,
        String code,
        BigDecimal load) {
}
