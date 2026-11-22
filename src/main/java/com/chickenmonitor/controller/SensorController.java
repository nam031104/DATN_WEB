package com.chickenmonitor.controller;

import com.chickenmonitor.entity.Sensor;
import com.chickenmonitor.entity.SensorData;
import com.chickenmonitor.entity.User;
import com.chickenmonitor.dto.request.DisplayNameRequest;
import com.chickenmonitor.dto.request.SensorAlertConfigRequest;
import com.chickenmonitor.dto.response.SensorDataResponse;
import com.chickenmonitor.dto.response.SensorResponse;
import com.chickenmonitor.repository.DeviceRepository;
import com.chickenmonitor.repository.SensorDataRepository;
import com.chickenmonitor.repository.SensorRepository;
import com.chickenmonitor.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.util.List;

@RestController
@RequestMapping("/api/sensors")
@RequiredArgsConstructor
@CrossOrigin(origins = "http://localhost:3000")
public class SensorController {

    private final SensorRepository sensorRepository;
    private final SensorDataRepository sensorDataRepository;
    private final UserRepository userRepository;
    private final DeviceRepository deviceRepository;

    @GetMapping("/device/{deviceId}")
    public ResponseEntity<List<SensorResponse>> getSensorsByDeviceId(@PathVariable Long deviceId,
                                                                      Authentication authentication) {
        User user = currentUser(authentication);
        if (deviceRepository.findByDeviceIdAndFarmUserUserId(deviceId, user.getUserId()).isEmpty()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
        return ResponseEntity.ok(sensorRepository.findByDeviceDeviceId(deviceId).stream().map(this::toResponse).toList());
    }

    @GetMapping("/{id}")
    public ResponseEntity<SensorResponse> getSensorById(@PathVariable Long id, Authentication authentication) {
        return ResponseEntity.ok(toResponse(ownedSensor(id, authentication)));
    }

    @PutMapping("/{id}/name")
    public ResponseEntity<SensorResponse> updateName(
            @PathVariable Long id, @RequestBody DisplayNameRequest request,
            Authentication authentication) {
        Sensor sensor = ownedSensor(id, authentication);
        sensor.setName(requireDisplayName(request.name()));
        return ResponseEntity.ok(toResponse(sensorRepository.save(sensor)));
    }

    @PutMapping("/{id}/alert-config")
    public ResponseEntity<SensorResponse> updateAlertConfig(
            @PathVariable Long id, @RequestBody SensorAlertConfigRequest request,
            Authentication authentication) {
        Sensor sensor = ownedSensor(id, authentication);
        if (request.thresholdMin() == null || request.normalMin() == null
                || request.normalMax() == null || request.thresholdMax() == null
                || !Double.isFinite(request.thresholdMin()) || !Double.isFinite(request.normalMin())
                || !Double.isFinite(request.normalMax()) || !Double.isFinite(request.thresholdMax())
                || request.thresholdMin() >= request.normalMin()
                || request.normalMin() > request.normalMax()
                || request.normalMax() >= request.thresholdMax()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Ngưỡng cần thỏa mãn: tối thiểu < hồi phục tối thiểu <= hồi phục tối đa < tối đa.");
        }
        if (request.alertCooldownMinutes() == null || request.alertCooldownMinutes() < 1) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Thời gian nhắc lại phải ít nhất 1 phút.");
        }

        sensor.setThresholdMin(request.thresholdMin());
        sensor.setNormalMin(request.normalMin());
        sensor.setNormalMax(request.normalMax());
        sensor.setThresholdMax(request.thresholdMax());
        sensor.setAlertCooldownMinutes(request.alertCooldownMinutes());
        sensor.setAlertState(0);
        sensor.setRecoveryCount(0);
        sensor.setLastAlertAt(null);
        return ResponseEntity.ok(toResponse(sensorRepository.save(sensor)));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteSensor(@PathVariable Long id, Authentication authentication) {
        sensorRepository.delete(ownedSensor(id, authentication));
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/{sensorId}/data")
    public ResponseEntity<List<SensorDataResponse>> getSensorDataBySensorId(
            @PathVariable Long sensorId, @RequestParam(defaultValue = "week") String period,
            Authentication authentication) {
        User user = userRepository.findByUsername(authentication.getName())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED));
        if (sensorRepository.findBySensorIdAndDeviceFarmUserUserId(sensorId, user.getUserId()).isEmpty()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
        LocalDateTime from = switch (period.toLowerCase()) {
            case "day" -> LocalDateTime.now().minusDays(1);
            case "month" -> LocalDateTime.now().minusDays(30);
            case "week" -> LocalDateTime.now().minusDays(7);
            default -> throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Khoảng thời gian không hợp lệ.");
        };
        List<SensorDataResponse> data = sensorDataRepository
                .findTop500BySensorSensorIdAndCreatedAtAfterOrderByCreatedAtDesc(sensorId, from)
                .stream()
                .sorted(java.util.Comparator.comparing(SensorData::getCreatedAt))
                .map(item -> new SensorDataResponse(item.getSensordataId(), item.getValue(), item.getUnit(), item.getCreatedAt()))
                .toList();
        return ResponseEntity.ok(data);
    }

    private Sensor ownedSensor(Long id, Authentication authentication) {
        User user = currentUser(authentication);
        return sensorRepository.findBySensorIdAndDeviceFarmUserUserId(id, user.getUserId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }

    private User currentUser(Authentication authentication) {
        return userRepository.findByUsername(authentication.getName())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED));
    }

    private SensorResponse toResponse(Sensor sensor) {
        return new SensorResponse(sensor.getSensorId(), sensor.getExternalCode(), sensor.getTypeSensor(),
                sensor.getName(), sensor.getDevice().getDeviceId(), sensor.getThresholdMin(), sensor.getThresholdMax(),
                sensor.getNormalMin(), sensor.getNormalMax(), sensor.getAlertState(),
                sensor.getAlertCooldownMinutes(), sensor.getRecoveryCount());
    }

    private String requireDisplayName(String name) {
        if (name == null || name.isBlank() || name.trim().length() > 100) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Tên hiển thị cảm biến phải có từ 1 đến 100 ký tự.");
        }
        return name.trim();
    }
}