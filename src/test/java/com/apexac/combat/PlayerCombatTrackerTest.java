package com.apexac.combat;

import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;

class PlayerCombatTrackerTest {
    @Test
    void retainsNewestActionsInChronologicalOrder() {
        PlayerCombatTracker tracker = new PlayerCombatTracker(16);
        for (int i = 0; i < 20; i++) {
            tracker.record(new CombatAction(CombatActionType.SWING, i, i + 1L,
                    null, -1, "DIAMOND_SWORD", -1.0, false));
        }
        CombatAction[] recent = tracker.snapshot();
        assertEquals(16, recent.length);
        assertEquals(4L, recent[0].serverTick());
        assertEquals(19L, recent[15].serverTick());
    }

    @Test
    void countsOnlyRequestedActionTypeInWindow() {
        PlayerCombatTracker tracker = new PlayerCombatTracker(16);
        tracker.record(new CombatAction(CombatActionType.SWING, 1, 100L, null, -1, "AIR", -1, false));
        tracker.record(new CombatAction(CombatActionType.CONFIRMED_HIT, 2, 200L,
                UUID.randomUUID(), 42, "SWORD", 3.2, false));
        tracker.record(new CombatAction(CombatActionType.SWING, 3, 300L, null, -1, "AIR", -1, false));
        assertEquals(1, tracker.countSince(CombatActionType.SWING, 350L, 100L));
    }
}
