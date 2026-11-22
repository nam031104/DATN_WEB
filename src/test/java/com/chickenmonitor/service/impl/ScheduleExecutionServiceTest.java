package com.chickenmonitor.service.impl;

import com.chickenmonitor.entity.Actor;
import com.chickenmonitor.entity.Device;
import com.chickenmonitor.entity.Schedule;
import com.chickenmonitor.ingestion.MqttIntegrationService;
import com.chickenmonitor.repository.ScheduleRepository;
import com.chickenmonitor.service.ActorService;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

class ScheduleExecutionServiceTest {
    @Test
    void feedSchedulePublishesItsAmountInsteadOfAnOnOffCommand() {
        ScheduleRepository schedules = mock(ScheduleRepository.class);
        MqttIntegrationService mqtt = mock(MqttIntegrationService.class);
        Actor actor = Actor.builder()
                .actorId(7L)
                .typeActor("FEED")
                .device(Device.builder().deviceId(3L).deviceCode("coop-3").build())
                .build();
        BigDecimal amount = new BigDecimal("1.250");
        Schedule schedule = Schedule.builder()
                .scheduleId(12L)
                .actor(actor)
                .feedAmount(amount)
                .build();
        when(schedules.findByExecutionTimeBetween(any(), any())).thenReturn(List.of(schedule));

        new ScheduleExecutionService(schedules, mqtt, mock(ActorService.class)).executeDueSchedules();

        verify(mqtt).publishFeed(actor.getDevice(), actor, amount);
        verify(mqtt, never()).publishActorCommand(any(), any(), anyInt(), anyInt());
        assertEquals(LocalDate.now(), schedule.getLastExecutedDate());
    }

    @Test
    void oneTimeScheduleIsExecutedOnceWhenItsMinuteWasMissedEarlierToday() {
        ScheduleRepository schedules = mock(ScheduleRepository.class);
        MqttIntegrationService mqtt = mock(MqttIntegrationService.class);
        Actor actor = Actor.builder()
                .actorId(7L)
                .typeActor("FEED")
                .device(Device.builder().deviceId(3L).deviceCode("coop-3").build())
                .build();
        LocalDate today = LocalDate.now();
        Schedule schedule = Schedule.builder()
                .scheduleId(13L)
                .actor(actor)
                .repeatType("ONCE")
                .executionDate(today)
                .executionTime(LocalTime.now().minusMinutes(1))
                .feedAmount(new BigDecimal("0.75"))
                .isExecuted(false)
                .build();
        when(schedules.findByExecutionTimeBetween(any(), any())).thenReturn(List.of());
        when(schedules.findByRepeatTypeAndExecutionDateAndExecutionTimeLessThanEqualAndIsExecutedFalse(
                eq("ONCE"), eq(today), any(LocalTime.class))).thenReturn(List.of(schedule));

        new ScheduleExecutionService(schedules, mqtt, mock(ActorService.class)).executeDueSchedules();

        verify(mqtt).publishFeed(actor.getDevice(), actor, new BigDecimal("0.75"));
        assertTrue(schedule.getIsExecuted());
    }
}
