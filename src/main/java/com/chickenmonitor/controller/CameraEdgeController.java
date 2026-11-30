package com.chickenmonitor.controller;

import com.chickenmonitor.service.CameraEdgeRelay;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HashMap;
import java.util.Map;

@RestController
@RequestMapping("/api/camera-edge/{nodeId}/jobs")
public class CameraEdgeController {
    private final CameraEdgeRelay relay;
    private final String localToken;
    private final Map<String, String> edgeTokens;

    public CameraEdgeController(CameraEdgeRelay relay,
                                @Value("${CHICKEN_CAMERA_TOKEN:}") String localToken,
                                @Value("${CAMERA_EDGE_TOKENS:}") String tokens) {
        this.relay = relay;
        this.localToken = localToken;
        var parsed = new HashMap<String, String>();
        if (!tokens.isBlank()) {
            for (String item : tokens.split(",", -1)) {
                String[] pair = item.trim().split("=", 2);
                if (pair.length != 2 || !pair[0].trim().matches("[A-Za-z0-9_-]{1,64}")
                        || pair[1].trim().length() < 32
                        || parsed.putIfAbsent(pair[0].trim(), pair[1].trim()) != null) {
                    throw new IllegalArgumentException("CAMERA_EDGE_TOKENS requires unique nodeId=token entries");
                }
            }
        }
        this.edgeTokens = Map.copyOf(parsed);
    }

    @GetMapping
    public ResponseEntity<CameraEdgeRelay.Job> poll(@PathVariable String nodeId,
                                                   @RequestHeader(value = "Authorization", required = false) String header)
            throws InterruptedException {
        authorize(nodeId, header);
        var job = relay.poll(nodeId);
        return job == null ? ResponseEntity.noContent().build() : ResponseEntity.ok(job);
    }

    @PostMapping("/{jobId}")
    public ResponseEntity<Void> upload(@PathVariable String nodeId, @PathVariable String jobId,
                                       @RequestHeader(value = "Authorization", required = false) String header,
                                       @RequestHeader("X-Camera-Status") int status,
                                       HttpServletRequest request) throws IOException {
        authorize(nodeId, header);
        if (status < 200 || status > 599) throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        var transfer = relay.claim(nodeId, jobId);
        if (transfer == null) return ResponseEntity.notFound().build();
        try (var output = transfer.output()) {
            if (!transfer.begin(new CameraEdgeRelay.Metadata(status,
                    request.getHeader("X-Camera-Content-Type"), request.getHeader("X-Camera-Content-Length"),
                    request.getHeader("X-Camera-Content-Range"), request.getHeader("X-Camera-Accept-Ranges")))) {
                return ResponseEntity.notFound().build();
            }
            request.getInputStream().transferTo(output);
        }
        return ResponseEntity.noContent().build();
    }

    private void authorize(String nodeId, String header) {
        String token = edgeTokens.isEmpty() && "local".equals(nodeId) ? localToken : edgeTokens.get(nodeId);
        if (token == null || token.isBlank() || header == null || !MessageDigest.isEqual(
                header.getBytes(StandardCharsets.UTF_8), ("Bearer " + token).getBytes(StandardCharsets.UTF_8))) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
        }
    }
}
