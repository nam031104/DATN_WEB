package com.chickenmonitor.controller;

import com.chickenmonitor.dto.MqttDto.CameraReplyDto;
import com.chickenmonitor.entity.Device;
import com.chickenmonitor.ingestion.MqttHandle.CameraReplyHandler;
import com.chickenmonitor.ingestion.MqttIntegrationService;
import com.chickenmonitor.repository.DeviceRepository;
import com.chickenmonitor.repository.UserRepository;
import com.chickenmonitor.service.CameraEdgeRelay;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.util.HtmlUtils;

import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

@RestController
public class CameraAiController {
    private final DeviceRepository devices;
    private final UserRepository users;
    private final MqttIntegrationService mqtt;
    private final CameraReplyHandler replies;
    private final JdbcTemplate jdbc;
    private final CameraEdgeRelay relay;
    private final Map<String, CameraRoute> routes = new ConcurrentHashMap<>();

    public CameraAiController(DeviceRepository devices, UserRepository users, MqttIntegrationService mqtt,
                              CameraReplyHandler replies, JdbcTemplate jdbc, CameraEdgeRelay relay) {
        this.devices = devices;
        this.users = users;
        this.mqtt = mqtt;
        this.replies = replies;
        this.jdbc = jdbc;
        this.relay = relay;
    }

    @PostMapping("/api/cameras/{deviceId}/ai")
    public Map<String, String> open(@PathVariable Long deviceId, Authentication auth) {
        Device device = owned(deviceId, auth);
        String code = cameraCode(device);
        discover(code);
        return Map.of("url", "/cameras/" + code + "/");
    }

    @GetMapping("/api/cameras/{deviceId}/ai/view")
    public ResponseEntity<Void> openPage(@PathVariable Long deviceId, @RequestParam(required = false) String at,
                                         Authentication auth) {
        String code = cameraCode(owned(deviceId, auth));
        String address = "/cameras/" + code + "/";
        if (at != null) {
            try {
                address += "recordings?at=" + Instant.parse(at);
            } catch (java.time.format.DateTimeParseException error) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid recording time");
            }
        }
        return ResponseEntity.status(HttpStatus.SEE_OTHER).location(URI.create(address)).build();
    }

    private static String cameraCode(Device device) {
        String code = device.getDeviceCode();
        if (code == null || !code.matches("[A-Za-z0-9_-]{1,64}")) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid camera code");
        }
        return code;
    }

    private CameraRoute discover(String code) {
        var requestId = UUID.randomUUID().toString();
        var future = replies.expect(requestId, code, reply -> relay.online(reply.nodeId()));
        try {
            mqtt.publishCameraRequest(new CameraReplyDto(code, requestId));
            var reply = future.get(5, TimeUnit.SECONDS);
            var route = new CameraRoute(reply.nodeId(), Instant.now().plus(Duration.ofMinutes(15)));
            routes.put(code, route);
            return route;
        } catch (InterruptedException error) {
            Thread.currentThread().interrupt();
            throw unavailable();
        } catch (ExecutionException | TimeoutException | IllegalStateException error) {
            throw unavailable();
        } finally {
            replies.discard(requestId);
        }
    }

    private record CameraRoute(String nodeId, Instant expiresAt) {
    }

    @GetMapping("/api/cameras/{deviceId}/ai/alerts")
    public Object alerts(@PathVariable Long deviceId, @RequestParam(required = false) Integer page,
                         Authentication auth) {
        owned(deviceId, auth);
        if (page != null && page < 1) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid alert page");
        }
        int limit = page == null ? 50 : 10;
        long offset = page == null ? 0 : (page - 1L) * limit;
        var items = jdbc.query("""
                SELECT event_id, event_type, occurred_at FROM camera_ai_alert
                WHERE device_id = ? AND active = TRUE
                ORDER BY occurred_at DESC, event_id DESC LIMIT ? OFFSET ?
                """, (rs, index) -> Map.of("eventId", rs.getString("event_id"), "event", rs.getString("event_type"),
                        "timestamp", Instant.ofEpochMilli(rs.getLong("occurred_at")).toString()), deviceId, limit, offset);
        if (page == null) return items;
        Long total = jdbc.queryForObject("""
                SELECT COUNT(*) FROM camera_ai_alert WHERE device_id = ? AND active = TRUE
                """, Long.class, deviceId);
        return Map.of("items", items, "page", page, "totalPages", (total + limit - 1) / limit);
    }

    @GetMapping("/cameras/{deviceCode}/{*resource}")
    public void view(@PathVariable String deviceCode, @PathVariable String resource,
                     @RequestParam(required = false) String day,
                     @RequestHeader(value = "Range", required = false) String range,
                     Authentication auth, HttpServletResponse response) throws IOException {
        if (!deviceCode.matches("[A-Za-z0-9_-]{1,64}")) throw missing();
        Device device = devices.findByDeviceCodeWithOwner(deviceCode)
                .filter(camera -> camera.getFarm().getUser().getUsername().equals(auth.getName()))
                .orElseThrow(CameraAiController::missing);

        String path = resource.isEmpty() ? "/" : resource;
        response.setHeader("Cache-Control", "no-store");
        response.setHeader("X-Content-Type-Options", "nosniff");
        if (path.equals("/") || path.equals("/recordings")) {
            render(device, deviceCode, path, response);
            return;
        }
        String suffix;
        String type;
        if (List.of("/api/status", "/api/alerts", "/api/recordings").contains(path)) {
            suffix = path;
            type = "application/json";
            if (path.equals("/api/recordings")) {
                if (day == null || !day.matches("[0-9]{4}-[0-9]{2}-[0-9]{2}")) {
                    throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
                }
                suffix += "?day=" + day;
            }
        } else if (path.equals("/video_feed")) {
            suffix = path;
            type = "multipart/x-mixed-replace; boundary=frame";
        } else if (path.matches("/recordings/media/[0-9]{4}-[0-9]{2}-[0-9]{2}/[A-Za-z0-9_-]{1,80}\\.mp4")) {
            suffix = path;
            type = "video/mp4";
        } else if (path.matches("/recordings/thumb/[0-9]{4}-[0-9]{2}-[0-9]{2}/[A-Za-z0-9_-]{1,80}\\.jpg")) {
            suffix = path;
            type = "image/jpeg";
        } else {
            throw missing();
        }

        CameraRoute route = routes.get(deviceCode);
        if (route == null || !route.expiresAt().isAfter(Instant.now()) || !relay.online(route.nodeId())) {
            route = discover(deviceCode);
        }
        try (var transfer = relay.request(route.nodeId(), "/cameras/" + deviceCode + suffix,
                range != null && range.matches("bytes=[0-9]*-[0-9]*") ? range : null)) {
            var info = transfer.await();
            if (info.status() == 404) throw missing();
            if (info.status() == 416) {
                response.setStatus(416);
                copyHeader(response, "Content-Range", info.contentRange());
                return;
            }
            if (info.status() != 200 && info.status() != 206) throw unavailable();

            response.setStatus(info.status());
            response.setContentType(type);
            response.setHeader("X-Accel-Buffering", "no");
            copyHeader(response, "Content-Range", info.contentRange());
            copyHeader(response, "Accept-Ranges", info.acceptRanges());
            if (info.contentLength() != null && info.contentLength().matches("[0-9]{1,18}")) {
                response.setContentLengthLong(Long.parseLong(info.contentLength()));
            }
            var body = transfer.input();
            var output = response.getOutputStream();
            byte[] buffer = new byte[16384];
            for (int size; (size = body.read(buffer)) != -1;) {
                output.write(buffer, 0, size);
                if (path.equals("/video_feed")) output.flush();
            }
        } catch (InterruptedException error) {
            Thread.currentThread().interrupt();
            throw unavailable();
        } catch (ExecutionException | TimeoutException error) {
            routes.remove(deviceCode, route);
            throw unavailable();
        } catch (IOException error) {
            if (!response.isCommitted()) throw unavailable();
        }
    }

    private static void render(Device device, String code, String path, HttpServletResponse response) throws IOException {
        String resource = path.equals("/") ? "camera-live.html" : "camera-recordings.html";
        var file = new ClassPathResource("camera-ai/" + resource);
        try (var input = file.getInputStream()) {
            String today = LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh")).toString();
            String name = device.getName() == null || device.getName().isBlank() ? code : device.getName();
            String page = new String(input.readAllBytes(), StandardCharsets.UTF_8)
                    .replace("EDGE_CAMERA_CODE", code).replace("EDGE_TODAY", today)
                    .replace("EDGE_DEVICE_ID", String.valueOf(device.getDeviceId()))
                    .replace("EDGE_CAMERA_NAME", HtmlUtils.htmlEscape(name));
            response.setContentType("text/html; charset=UTF-8");
            response.setHeader("X-Frame-Options", "SAMEORIGIN");
            response.getWriter().write(page);
        }
    }

    private static void copyHeader(HttpServletResponse response, String name, String value) {
        if (value != null && value.length() <= 128 && !value.contains("\r") && !value.contains("\n")) {
            response.setHeader(name, value);
        }
    }

    private Device owned(Long deviceId, Authentication auth) {
        var user = users.findByUsername(auth.getName()).orElseThrow(CameraAiController::missing);
        return devices.findByDeviceIdAndFarmUserUserId(deviceId, user.getUserId())
                .orElseThrow(CameraAiController::missing);
    }

    private static ResponseStatusException missing() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND);
    }

    private static ResponseStatusException unavailable() {
        return new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Camera AI unavailable");
    }
}
