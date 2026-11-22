package com.chickenmonitor.ingestion.MqttHandle;

import com.chickenmonitor.dto.MqttDto.FeedDto;
import com.chickenmonitor.entity.Actor;
import com.chickenmonitor.entity.Device;
import com.chickenmonitor.entity.Feed;
import com.chickenmonitor.ingestion.LiveUpdateHandler;
import com.chickenmonitor.ingestion.FeedCommandTracker;
import com.chickenmonitor.ingestion.MqttMessageHandler;
import com.chickenmonitor.repository.ActorRepository;
import com.chickenmonitor.repository.DeviceRepository;
import com.chickenmonitor.repository.FeedRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.math.BigDecimal;
import java.util.Map;

@Component
@RequiredArgsConstructor
public class FeedHandler implements MqttMessageHandler {
    private final ObjectMapper objectMapper;
    private final Logger log = LoggerFactory.getLogger(FeedHandler.class);
    private final DeviceRepository deviceRepository;
    private final LiveUpdateHandler liveUpdateHandler;
    private final ActorRepository actorRepository;
    private final FeedRepository feedRepository;
    private final FeedCommandTracker feedCommandTracker;

    @Override
    @Transactional
    public void handle(String topic, String payload) {
        try {
            FeedDto packet = objectMapper.readValue(payload, FeedDto.class);
            if (!topicMatchesDevice(topic, packet.idDevice())) {
                log.warn("Ignoring feed MQTT message whose device code does not match topic {}", topic);
                return;
            }
//            if (feedCommandTracker.consumeExpectedEcho(packet)) {
//                log.debug("Ignoring own feed command echo for device {}", packet.idDevice());
//                return;
//            }
            Device device = deviceRepository.findByDeviceCodeWithOwner(packet.idDevice()).orElse(null);
            if (device == null || device.getFarm() == null) {
                log.warn("Ignoring MQTT message for unprovisioned device code {}", packet.idDevice());
                return;
            }
            if (packet.code() == null || packet.code().isBlank()
                    || packet.load() == null || packet.load().compareTo(BigDecimal.ZERO) <= 0) {
                log.warn("Ignoring invalid feed MQTT message from {}", topic);
                return;
            }
            Actor actor = actorRepository
                    .findByDeviceDeviceIdAndExternalCode(device.getDeviceId(), packet.code().trim())
                    .orElse(null);
            if (actor == null) {
                log.warn("Ignoring feed MQTT message for unknown actor {} on device {}",
                        packet.code(), packet.idDevice());
                return;
            }

            Feed feed = feedRepository.save(Feed.builder()
                    .actor(actor)
                    .load(packet.load())
                    .build());
            Map<String, Object> update = Map.of(
                    "type", "feed",
                    "farmId", device.getFarm().getFarmId(),
                    "deviceId", device.getDeviceId(),
                    "feedId", feed.getFeedId(),
                    "load", feed.getLoad(),
                    "createdAt", feed.getCreatedAt());
            String username = device.getFarm().getUser().getUsername();
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    liveUpdateHandler.sendToUser(username, update);
                }
            });
            log.info("Saved feed record {} for actor {} on device {}",
                    feed.getFeedId(), actor.getExternalCode(), device.getDeviceCode());

        } catch (Exception exception) {
            log.error("Unable to process MQTT message from {}", topic, exception);
        }

    }

    private boolean topicMatchesDevice(String topic, String deviceCode) {
        String[] parts = topic.split("/", 3);
        return deviceCode != null && parts.length == 3 && parts[0].equals("chickenmonitor")
                && parts[1].equals(deviceCode)
                && (parts[2].equals("feed") || parts[2].equals("feedbutton"));
    }
}
