package com.chickenmonitor.dto.request;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;

public record ScheduleRequest(Long actorId, LocalTime executionTime, Integer status, Integer mode,
                              String note, BigDecimal feedAmount, String repeatType, LocalDate executionDate) {
}