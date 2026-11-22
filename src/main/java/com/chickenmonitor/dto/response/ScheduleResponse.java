package com.chickenmonitor.dto.response;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;

public record ScheduleResponse(Long scheduleId, Long actorId, String actorType, String actorName, String deviceName,
                               LocalTime executionTime, Integer status, Integer mode, String note,
                               BigDecimal feedAmount, String repeatType, LocalDate executionDate,
                               Boolean isExecuted) {
}