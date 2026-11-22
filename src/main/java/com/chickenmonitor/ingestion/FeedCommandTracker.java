package com.chickenmonitor.ingestion;

import com.chickenmonitor.dto.MqttDto.FeedDto;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

@Component
public class FeedCommandTracker {
    private final ConcurrentHashMap<FeedKey, AtomicInteger> pendingEchoes = new ConcurrentHashMap<>();

    public void expectEcho(FeedDto command) {
        pendingEchoes.computeIfAbsent(key(command), ignored -> new AtomicInteger()).incrementAndGet();
    }

    public void cancelExpectedEcho(FeedDto command) {
        pendingEchoes.computeIfPresent(key(command), (ignored, count) ->
                count.decrementAndGet() <= 0 ? null : count);
    }

    public boolean consumeExpectedEcho(FeedDto message) {
        AtomicInteger consumed = new AtomicInteger();
        pendingEchoes.computeIfPresent(key(message), (ignored, count) -> {
            consumed.set(1);
            return count.decrementAndGet() <= 0 ? null : count;
        });
        return consumed.get() == 1;
    }

    private FeedKey key(FeedDto packet) {
        return new FeedKey(packet.idDevice(), packet.code(),
                packet.load() == null ? null : packet.load().stripTrailingZeros());
    }

    private record FeedKey(String deviceCode, String actorCode, BigDecimal load) {
    }
}
