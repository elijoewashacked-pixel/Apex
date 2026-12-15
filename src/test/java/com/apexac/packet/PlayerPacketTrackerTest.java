package com.apexac.packet;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class PlayerPacketTrackerTest {
    private static PacketSample sample(long timestamp, boolean attack) {
        return new PacketSample(0L, timestamp, "TEST", attack, attack ? 7 : -1,
                false, false, false, 0, 0, 0, 0, 0, false);
    }

    @Test
    void processesEachPendingSampleInSequenceOutsideTheWriterPath() {
        PlayerPacketTracker tracker = new PlayerPacketTracker(32);
        tracker.record(sample(10, false));
        tracker.record(sample(20, true));
        tracker.record(sample(30, false));
        List<Long> sequences = new ArrayList<>();
        assertEquals(3, tracker.processNew(item -> sequences.add(item.sequence())));
        assertEquals(List.of(1L, 2L, 3L), sequences);
        assertEquals(0, tracker.processNew(item -> { throw new AssertionError("nothing pending"); }));
    }

    @Test
    void ringOverflowDropsOldestButKeepsNewestSequence() {
        PlayerPacketTracker tracker = new PlayerPacketTracker(32);
        for (int i = 1; i <= 40; i++) tracker.record(sample(i * 10L, i % 2 == 0));
        List<Long> sequences = new ArrayList<>();
        assertEquals(32, tracker.processNew(item -> sequences.add(item.sequence())));
        assertEquals(9L, sequences.getFirst());
        assertEquals(40L, sequences.getLast());
    }
}
