package com.apexac.movement;

import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PlayerMovementTrackerTest {
    private static final UUID WORLD = UUID.fromString("00000000-0000-0000-0000-000000000001");

    private MovementStateSnapshot snapshot(long tick, double x) {
        return new MovementStateSnapshot(
                tick, tick * 50L, WORLD, x, 64.0, 0.0, 0f, 0f,
                0.0, 0.0, 0.0, true, false, false, false,
                false, false, false, false, false, false, false, false,
                false, "SURVIVAL", "STONE", false, false
        );
    }

    @Test
    void historyIsBoundedAndChronologicalAfterWrap() {
        PlayerMovementTracker tracker = new PlayerMovementTracker(3, 4, 4);
        for (int i = 0; i < 5; i++) tracker.recordSnapshot(snapshot(i, i));

        MovementStateSnapshot[] snapshots = tracker.snapshotHistory();
        assertEquals(3, tracker.getHistorySize());
        assertEquals(2L, snapshots[0].serverTick());
        assertEquals(4L, snapshots[2].serverTick());
        assertEquals(4L, tracker.getLatestSnapshot().serverTick());
        assertEquals(3L, tracker.getPreviousSnapshot().serverTick());
    }

    @Test
    void resizeRetainsNewestSamples() {
        PlayerMovementTracker tracker = new PlayerMovementTracker(4, 4, 4);
        for (int i = 0; i < 4; i++) tracker.recordSnapshot(snapshot(i, i));
        tracker.resizeHistory(2);
        assertEquals(2, tracker.getHistorySize());
        assertEquals(2L, tracker.snapshotHistory()[0].serverTick());
        assertEquals(3L, tracker.getLatestSnapshot().serverTick());
    }

    @Test
    void impulseExpiresByTickWithoutMutation() {
        PlayerMovementTracker tracker = new PlayerMovementTracker(10, 4, 4);
        tracker.recordImpulse(ImpulseRecord.ImpulseSource.KNOCKBACK, 100L, 5000L, 0.4, 0.3, -0.2);
        assertTrue(tracker.hasActiveImpulse(100L, 10));
        assertTrue(tracker.hasActiveImpulse(110L, 10));
        assertFalse(tracker.hasActiveImpulse(111L, 10));
        assertFalse(tracker.hasActiveImpulse(99L, 10), "future-tick impulses must not be active");
        assertFalse(tracker.hasActiveImpulse(105L, -1), "negative age windows normalize to zero");
        assertEquals(1, tracker.snapshotImpulses().length);
    }

    @Test
    void teleportWindowRejectsFutureRecords() {
        PlayerMovementTracker tracker = new PlayerMovementTracker(10, 4, 4);
        tracker.recordTeleport(new TeleportRecord(
                100L, 5000L, WORLD, WORLD,
                0, 64, 0, 50, 70, 50, "COMMAND", false
        ));
        assertTrue(tracker.wasRecentlyTeleported(103L, 5));
        assertFalse(tracker.wasRecentlyTeleported(106L, 5));
        assertFalse(tracker.wasRecentlyTeleported(99L, 5));
        assertNotNull(tracker.getLatestTeleport());
    }

    @Test
    void clearReleasesAllHistoryReferences() {
        PlayerMovementTracker tracker = new PlayerMovementTracker(10, 4, 4);
        tracker.recordSnapshot(snapshot(1, 1));
        tracker.recordImpulse(ImpulseRecord.ImpulseSource.UNKNOWN, 1, 50, 0, 0, 0);
        tracker.recordTeleport(new TeleportRecord(1, 50, WORLD, WORLD, 0, 0, 0, 1, 1, 1, "PLUGIN", false));
        tracker.clear();
        assertEquals(0, tracker.getHistorySize());
        assertEquals(0, tracker.snapshotImpulses().length);
        assertEquals(0, tracker.snapshotTeleports().length);
        assertNull(tracker.getLatestSnapshot());
        assertNull(tracker.getLatestTeleport());
    }
}
