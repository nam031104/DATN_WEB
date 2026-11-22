package com.chickenmonitor.controller;

import com.chickenmonitor.dto.request.ScheduleRequest;
import com.chickenmonitor.dto.response.ScheduleResponse;
import com.chickenmonitor.entity.Actor;
import com.chickenmonitor.entity.Schedule;
import com.chickenmonitor.entity.User;
import com.chickenmonitor.repository.ActorRepository;
import com.chickenmonitor.repository.ScheduleRepository;
import com.chickenmonitor.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;

@RestController
@RequestMapping("/api/schedules")
@RequiredArgsConstructor
@CrossOrigin(origins = "http://localhost:3000")
public class ScheduleController {

    private final ScheduleRepository scheduleRepository;
    private final ActorRepository actorRepository;
    private final UserRepository userRepository;

    @GetMapping
    public ResponseEntity<List<ScheduleResponse>> getSchedules(Authentication authentication) {
        User user = currentUser(authentication);
        return ResponseEntity.ok(scheduleRepository.findByActorDeviceFarmUserUserIdOrderByExecutionTimeAsc(user.getUserId())
                .stream().map(this::toResponse).toList());
    }

    @PostMapping
    public ResponseEntity<ScheduleResponse> createSchedule(@RequestBody ScheduleRequest request,
                                                           Authentication authentication) {
        Actor actor = ownedActor(request.actorId(), authentication);
        String repeatType = normalizeRepeatType(request.repeatType());
        validateScheduleRequest(actor, request, repeatType);
        Schedule schedule = Schedule.builder().actor(actor).executionTime(request.executionTime())
                .executionDate("ONCE".equals(repeatType) ? request.executionDate() : null)
                .repeatType(repeatType)
                .status(isFeedActor(actor) ? null : request.status())
                .feedAmount(isFeedActor(actor) ? request.feedAmount() : null)
                .mode(1).isExecuted(false).note(request.note()).build();
        return ResponseEntity.status(HttpStatus.CREATED).body(toResponse(scheduleRepository.save(schedule)));
    }

    @PutMapping("/{id}")
    public ResponseEntity<ScheduleResponse> updateSchedule(@PathVariable Long id,
                                                           @RequestBody ScheduleRequest request,
                                                           Authentication authentication) {
        Schedule schedule = ownedSchedule(id, authentication);
        Actor actor = request.actorId() == null
                ? schedule.getActor()
                : ownedActor(request.actorId(), authentication);
        String repeatType = normalizeRepeatType(request.repeatType());
        validateScheduleRequest(actor, request, repeatType);
        schedule.setActor(actor);
        schedule.setExecutionTime(request.executionTime());
        schedule.setExecutionDate("ONCE".equals(repeatType) ? request.executionDate() : null);
        schedule.setRepeatType(repeatType);
        schedule.setStatus(isFeedActor(actor) ? null : request.status());
        schedule.setFeedAmount(isFeedActor(actor) ? request.feedAmount() : null);
        schedule.setIsExecuted(false);
        schedule.setLastExecutedDate(null);
        schedule.setNote(request.note());
        return ResponseEntity.ok(toResponse(scheduleRepository.save(schedule)));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteSchedule(@PathVariable Long id, Authentication authentication) {
        scheduleRepository.delete(ownedSchedule(id, authentication));
        return ResponseEntity.noContent().build();
    }

    private Schedule ownedSchedule(Long id, Authentication authentication) {
        return scheduleRepository.findByScheduleIdAndActorDeviceFarmUserUserId(id, currentUser(authentication).getUserId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }

    private Actor ownedActor(Long id, Authentication authentication) {
        if (id == null) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Cần chọn thiết bị.");
        return actorRepository.findByActorIdAndDeviceFarmUserUserId(id, currentUser(authentication).getUserId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }

    private User currentUser(Authentication authentication) {
        return userRepository.findByUsername(authentication.getName())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED));
    }

    private void validateScheduleRequest(Actor actor, ScheduleRequest request, String repeatType) {
        if (request.executionTime() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Cần chọn thời gian chạy lịch.");
        }
        if ("ONCE".equals(repeatType)) {
            LocalDate executionDate = request.executionDate();
            if (executionDate == null) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Lịch chạy một lần cần chọn ngày.");
            }
            if (!LocalDateTime.of(executionDate, request.executionTime()).isAfter(LocalDateTime.now())) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "Thời điểm chạy một lần phải ở trong tương lai.");
            }
        }
        if (isFeedActor(actor)) {
            BigDecimal amount = request.feedAmount();
            if (amount == null || amount.signum() <= 0) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "Lượng thức ăn cần lớn hơn 0 kg.");
            }
            BigDecimal normalized = amount.stripTrailingZeros();
            int integerDigits = Math.max(0, normalized.precision() - normalized.scale());
            if (normalized.scale() > 3 || integerDigits > 7) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "Lượng thức ăn tối đa gồm 7 chữ số nguyên và 3 chữ số thập phân.");
            }
        } else if (request.status() == null || (request.status() != 0 && request.status() != 1)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Cần chọn trạng thái bật hoặc tắt cho actor này.");
        }
    }

    private String normalizeRepeatType(String repeatType) {
        String normalized = repeatType == null || repeatType.isBlank()
                ? "DAILY"
                : repeatType.trim().toUpperCase(Locale.ROOT);
        if (!"ONCE".equals(normalized) && !"DAILY".equals(normalized)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Kiểu nhắc lại chỉ nhận ONCE hoặc DAILY.");
        }
        return normalized;
    }

    private boolean isFeedActor(Actor actor) {
        return actor.getTypeActor() != null
                && actor.getTypeActor().trim().toUpperCase(Locale.ROOT).equals("FEED");
    }

    private ScheduleResponse toResponse(Schedule schedule) {
        return new ScheduleResponse(schedule.getScheduleId(), schedule.getActor().getActorId(),
                schedule.getActor().getTypeActor(), schedule.getActor().getName(),
                schedule.getActor().getDevice().getName(),
                schedule.getExecutionTime(), schedule.getStatus(), schedule.getMode(), schedule.getNote(),
                schedule.getFeedAmount(), schedule.getRepeatType(), schedule.getExecutionDate(),
                schedule.getIsExecuted());
    }
}
