package com.chickenmonitor.dto.request;

import java.math.BigDecimal;

public record FeedCommandRequest(Long actorId, BigDecimal load) {
}
