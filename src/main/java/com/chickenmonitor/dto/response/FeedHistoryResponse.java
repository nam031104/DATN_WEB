package com.chickenmonitor.dto.response;

import java.math.BigDecimal;
import java.util.List;

public record FeedHistoryResponse(
        BigDecimal totalAmount,
        Long feedCount,
        List<FeedDeviceSummaryResponse> byDevice,
        List<FeedRecordResponse> records) {
}
