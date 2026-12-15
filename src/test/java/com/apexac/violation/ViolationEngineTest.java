package com.apexac.violation;

import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ViolationEngineTest {
    @Test
    void accumulatesDistinctSignalsAndReturnsRecentEvidence() {
        ViolationEngine engine = new ViolationEngine(30.0);
        UUID player = UUID.randomUUID();
        long now = System.currentTimeMillis();
        engine.record(new CheckSignal(player, "reach", "Reach", "COMBAT", 10, now, 0.8, 2.0, "extended range"));
        engine.record(new CheckSignal(player, "packet-sanity", "Packet Sanity", "PACKET", 11, now + 1, 0.99, 3.0, "bad packet"));
        ViolationSnapshot snapshot = engine.snapshot(player, 60_000L);
        assertEquals(2, snapshot.distinctChecksInWindow());
        assertEquals(2, engine.getRecentSignals(player, 10).size());
        assertTrue(snapshot.totalViolationLevel() >= 4.9);
    }

    @Test
    void futureTimestampsAndOversizedSignalsAreClamped() {
        long future = System.currentTimeMillis() + 60_000L;
        CheckSignal signal = new CheckSignal(UUID.randomUUID(), "reach", "Reach", "COMBAT",
                -5L, future, 2.0, Double.MAX_VALUE, "test");
        assertTrue(signal.serverTick() >= 0L);
        assertTrue(signal.timestampMillis() <= System.currentTimeMillis());
        assertEquals(1.0, signal.confidence());
        assertEquals(100.0, signal.violationAdded());
    }

    @Test
    void boundsAndSanitizesSignalText() {
        String longText = "x".repeat(400);
        CheckSignal signal = new CheckSignal(UUID.randomUUID(), "reach", longText, "COMBAT\nBAD", 1,
                System.currentTimeMillis(), 4.0, -1.0, "a\nb".repeat(200));
        assertEquals(96, signal.checkName().length());
        assertEquals("COMBAT BAD", signal.category());
        assertTrue(signal.confidence() <= 1.0);
        assertEquals(0.0, signal.violationAdded());
        assertTrue(signal.detail().length() <= 240);
    }
}
