package com.chickenmonitor.controller;

import com.chickenmonitor.dto.response.FeedDeviceSummaryResponse;
import com.chickenmonitor.dto.response.FeedHistoryResponse;
import com.chickenmonitor.dto.response.FeedRecordResponse;
import com.chickenmonitor.dto.request.FeedCommandRequest;
import com.chickenmonitor.entity.Actor;
import com.chickenmonitor.entity.User;
import com.chickenmonitor.ingestion.MqttIntegrationService;
import com.chickenmonitor.repository.ActorRepository;
import com.chickenmonitor.repository.DeviceRepository;
import com.chickenmonitor.repository.FeedRepository;
import com.chickenmonitor.repository.FarmRepository;
import com.chickenmonitor.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

@RestController
@RequestMapping("/api/feeds")
@RequiredArgsConstructor
public class FeedController {

    private final FeedRepository feedRepository;
    private final UserRepository userRepository;
    private final FarmRepository farmRepository;
    private final DeviceRepository deviceRepository;
    private final ActorRepository actorRepository;
    private final MqttIntegrationService mqttIntegrationService;

    @GetMapping
    public FeedHistoryResponse getFeedHistory(
            @RequestParam(defaultValue = "week") String period,
            @RequestParam(required = false) Long farmId,
            @RequestParam(required = false) Long deviceId,
            Authentication authentication) {
        User user = userRepository.findByUsername(authentication.getName())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED));
        if (farmId != null && farmRepository.findByFarmIdAndUserUserId(farmId, user.getUserId()).isEmpty()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
        if (deviceId != null && deviceRepository
                .findByDeviceIdAndFarmUserUserId(deviceId, user.getUserId()).isEmpty()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
        if (deviceId != null && farmId != null && deviceRepository
                .findByDeviceIdAndFarmFarmId(deviceId, farmId).isEmpty()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }

        LocalDateTime from = switch (period.toLowerCase()) {
            case "day" -> LocalDateTime.now().minusDays(1);
            case "week" -> LocalDateTime.now().minusDays(7);
            case "month" -> LocalDateTime.now().minusDays(30);
            default -> throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Khoảng thời gian không hợp lệ.");
        };
        List<FeedDeviceSummaryResponse> summaries = feedRepository
                .summarizeByDevice(user.getUserId(), from, farmId, deviceId);
        List<FeedRecordResponse> records = feedRepository
                .findRecentRecords(user.getUserId(), from, farmId, deviceId, PageRequest.of(0, 500))
                .stream()
                .map(feed -> new FeedRecordResponse(
                        feed.getFeedId(),
                        feed.getLoad(),
                        feed.getCreatedAt(),
                        feed.getActor().getDevice().getDeviceId(),
                        feed.getActor().getDevice().getName(),
                        feed.getActor().getName()))
                .toList();
        BigDecimal total = summaries.stream()
                .map(FeedDeviceSummaryResponse::totalAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        long count = summaries.stream().mapToLong(FeedDeviceSummaryResponse::feedCount).sum();
        return new FeedHistoryResponse(total, count, summaries, records);
    }

    @PostMapping("/command")
    public ResponseEntity<?> requestFeed(@RequestBody FeedCommandRequest request, Authentication authentication) {
        User user = userRepository.findByUsername(authentication.getName())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED));
        if (request.actorId() == null || request.load() == null || request.load().signum() <= 0
                || request.load().stripTrailingZeros().scale() > 3
                || request.load().stripTrailingZeros().precision() > 10) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Cần chọn bộ cấp và nhập lượng thức ăn dương, tối đa 3 chữ số thập phân.");
        }
        Actor actor = actorRepository.findByActorIdAndDeviceFarmUserUserId(request.actorId(), user.getUserId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        try {
            mqttIntegrationService.publishFeed(actor.getDevice(), actor, request.load());
        } catch (IllegalStateException exception) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, exception.getMessage());
        } catch (IllegalArgumentException exception) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, exception.getMessage());
        }
        return ResponseEntity.accepted().body(java.util.Map.of(
                "message", "Đã gửi yêu cầu; lịch sử sẽ được ghi sau khi thiết bị xác nhận.",
                "actorId", actor.getActorId()));
    }
}
