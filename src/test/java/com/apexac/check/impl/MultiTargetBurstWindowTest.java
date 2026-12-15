package com.apexac.check.impl;

import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;

class MultiTargetBurstWindowTest {
    @Test
    void countsDistinctTargetsWithinTwoTicks() {
        MultiTargetBurstWindow window = new MultiTargetBurstWindow();
        UUID a = UUID.randomUUID();
        UUID b = UUID.randomUUID();
        UUID c = UUID.randomUUID();
        assertEquals(1, window.record(50L, a));
        assertEquals(1, window.record(50L, a));
        assertEquals(2, window.record(51L, b));
        assertEquals(3, window.record(51L, c));
    }

    @Test
    void resetsOutsideTwoTickWindow() {
        MultiTargetBurstWindow window = new MultiTargetBurstWindow();
        window.record(50L, UUID.randomUUID());
        assertEquals(1, window.record(52L, UUID.randomUUID()));
    }
}
