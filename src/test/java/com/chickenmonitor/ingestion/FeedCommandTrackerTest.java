package com.chickenmonitor.ingestion;

import com.chickenmonitor.dto.MqttDto.FeedDto;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FeedCommandTrackerTest {

    @Test
    void consumesOnlyTheMatchingCommandEchoOnce() {
        FeedCommandTracker tracker = new FeedCommandTracker();
        tracker.expectEcho(new FeedDto("device-1", "feeder-1", new BigDecimal("1.000")));

        assertFalse(tracker.consumeExpectedEcho(
                new FeedDto("device-1", "feeder-2", new BigDecimal("1.000"))));
        assertTrue(tracker.consumeExpectedEcho(
                new FeedDto("device-1", "feeder-1", new BigDecimal("1"))));
        assertFalse(tracker.consumeExpectedEcho(
                new FeedDto("device-1", "feeder-1", new BigDecimal("1"))));
    }
}
