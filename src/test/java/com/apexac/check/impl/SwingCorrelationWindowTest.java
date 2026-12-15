package com.apexac.check.impl;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class SwingCorrelationWindowTest {
    @Test
    void swingBeforeHitCorrelatesWithinTwoTicks() {
        SwingCorrelationWindow window = new SwingCorrelationWindow();
        window.recordSwing(100L);
        assertEquals(0, window.recordHit(102L));
        assertEquals(0, window.pendingHits());
    }

    @Test
    void swingAfterHitCorrelatesWithinTwoTicks() {
        SwingCorrelationWindow window = new SwingCorrelationWindow();
        window.recordHit(100L);
        assertEquals(1, window.pendingHits());
        window.recordSwing(101L);
        assertEquals(0, window.pendingHits());
        assertEquals(0, window.consecutiveUnswungHits());
    }

    @Test
    void repeatedUnmatchedHitsBecomeConsecutiveMisses() {
        SwingCorrelationWindow window = new SwingCorrelationWindow();
        for (long tick = 0L; tick <= 20L; tick += 4L) {
            window.recordHit(tick);
        }
        assertEquals(5, window.consecutiveUnswungHits());
    }
}
