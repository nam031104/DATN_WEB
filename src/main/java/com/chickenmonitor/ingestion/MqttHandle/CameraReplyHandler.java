package com.chickenmonitor.ingestion.MqttHandle;

import com.chickenmonitor.dto.MqttDto.CameraReplyDto;
import com.chickenmonitor.ingestion.MqttMessageHandler;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;

@Component
@RequiredArgsConstructor
public class CameraReplyHandler implements MqttMessageHandler {
    private static final Logger log = LoggerFactory.getLogger(CameraReplyHandler.class);
    private final ObjectMapper objectMapper;
    private final ConcurrentHashMap<String, Pending> pending = new ConcurrentHashMap<>();

    public CompletableFuture<CameraReplyDto> expect(String requestId, String deviceCode,
                                                    Predicate<CameraReplyDto> acceptsNode) {
        var future = new CompletableFuture<CameraReplyDto>();
        pending.put(requestId, new Pending(deviceCode, future, acceptsNode));
        return future;
    }

    public void discard(String requestId) {
        pending.remove(requestId);
    }

    @Override
    public void handle(String topic, String payload) {
        try {
            var reply = objectMapper.readValue(payload, CameraReplyDto.class);
            if (reply.requestId() == null || reply.deviceCode() == null
                    || !topic.equals("chickenmonitor/" + reply.deviceCode() + "/cam/reply")) {
                return;
            }
            var waiting = pending.get(reply.requestId());
            if (waiting != null && waiting.deviceCode().equals(reply.deviceCode())
                    && waiting.acceptsNode().test(reply)) {
                waiting.future().complete(reply);
            }
        } catch (Exception error) {
            log.warn("Invalid camera response on {}", topic, error);
        }
    }

    private record Pending(String deviceCode, CompletableFuture<CameraReplyDto> future,
                           Predicate<CameraReplyDto> acceptsNode) {
    }
}
