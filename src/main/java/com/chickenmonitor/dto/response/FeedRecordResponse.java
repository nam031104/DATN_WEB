package com.chickenmonitor.dto.response;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record FeedRecordResponse(
        Long feedId,
        BigDecimal amount,
        LocalDateTime createdAt,
        Long deviceId,
        String deviceName,
        String actorName) {
}
