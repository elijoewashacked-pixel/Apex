package com.apexac.check.impl;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MovementPacketRateWindowTest {
    private static final long SECOND = 1_000_000_000L;

    @Test
    void normalTwentyUpdatesPerSecondDoesNotCrossTimerThreshold() {
        MovementPacketRateWindow window = new MovementPacketRateWindow(192);
        long start = 10L * SECOND;
        for (int i = 0; i < 160; i++) window.record(start + i * 50_000_000L);
        double rate = window.ratePerSecond(start + 159 * 50_000_000L,
                5L * SECOND, 122, 4_500_000_000L);
        assertEquals(0.0, rate);
    }

    @Test
    void sustainedThirtyUpdatesPerSecondIsAboveThreshold() {
        MovementPacketRateWindow window = new MovementPacketRateWindow(192);
        long start = 20L * SECOND;
        for (int i = 0; i < 160; i++) window.record(start + i * 33_333_333L);
        double rate = window.ratePerSecond(start + 159L * 33_333_333L,
                5L * SECOND, 122, 4_500_000_000L);
        assertTrue(rate > 26.0, "expected sustained packet rate above conservative timer threshold");
    }
}
