package com.chickenmonitor.dto.response;

import java.math.BigDecimal;

public record FeedDeviceSummaryResponse(
        Long deviceId,
        String deviceName,
        BigDecimal totalAmount,
        Long feedCount) {
}
