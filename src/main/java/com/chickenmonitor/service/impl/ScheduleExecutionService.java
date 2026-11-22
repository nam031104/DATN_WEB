package com.chickenmonitor.service.impl;

import com.chickenmonitor.entity.Actor;
import com.chickenmonitor.entity.Schedule;
import com.chickenmonitor.ingestion.MqttIntegrationService;
import com.chickenmonitor.repository.ScheduleRepository;
import com.chickenmonitor.service.ActorService;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class ScheduleExecutionService {

    private static final Logger log = LoggerFactory.getLogger(ScheduleExecutionService.class);
    private final ScheduleRepository scheduleRepository;
    private final MqttIntegrationService mqttIntegrationService;
    private final ActorService actorService;

    @Scheduled(cron = "0 * * * * *")
    @Transactional
    public void executeDueSchedules() {
        LocalTime now = LocalTime.now().withSecond(0).withNano(0);
        LocalDate today = LocalDate.now();
        var dueSchedules = new ArrayList<>(scheduleRepository.findByExecutionTimeBetween(now, now));
        Set<Long> includedScheduleIds = new HashSet<>();
        dueSchedules.forEach(schedule -> includedScheduleIds.add(schedule.getScheduleId()));
        for (Schedule schedule : scheduleRepository
                .findByRepeatTypeAndExecutionDateAndExecutionTimeLessThanEqualAndIsExecutedFalse(
                        "ONCE", today, now)) {
            if (includedScheduleIds.add(schedule.getScheduleId())) dueSchedules.add(schedule);
        }

        for (Schedule schedule : dueSchedules) {
            boolean oneTime = "ONCE".equalsIgnoreCase(schedule.getRepeatType());
            if (oneTime) {
                if (Boolean.TRUE.equals(schedule.getIsExecuted())
                        || !today.equals(schedule.getExecutionDate())) continue;
            } else if (today.equals(schedule.getLastExecutedDate())) {
                continue;
            }
            try {
                Actor actor = schedule.getActor();
                if (isFeedActor(actor)) {
                    if (schedule.getFeedAmount() == null || schedule.getFeedAmount().signum() <= 0) {
                        log.warn("Feed schedule {} has no valid amount; skipping execution.",
                                schedule.getScheduleId());
                        continue;
                    }
                    mqttIntegrationService.publishFeed(actor.getDevice(), actor, schedule.getFeedAmount());
                } else {
                    int mode = actor.getMode() != null && actor.getMode() == 2 ? 2 : 1;
                    mqttIntegrationService.publishActorCommand(
                            actor.getDevice(), actor, mode, schedule.getStatus() == null ? 0 : schedule.getStatus());
                }
                if (!oneTime) schedule.setLastExecutedDate(today);
                schedule.setIsExecuted(true);
                scheduleRepository.save(schedule);
            } catch (IllegalStateException exception) {
                log.debug("Schedule {} is waiting for MQTT connectivity", schedule.getScheduleId());
            } catch (IllegalArgumentException exception) {
                log.warn("Schedule {} has an invalid command and was not executed: {}",
                        schedule.getScheduleId(), exception.getMessage());
            }
        }
    }

    private boolean isFeedActor(Actor actor) {
        return actor.getTypeActor() != null
                && actor.getTypeActor().trim().toUpperCase(Locale.ROOT).equals("FEED");
    }
}