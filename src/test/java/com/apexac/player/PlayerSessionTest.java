package com.apexac.player;

import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class PlayerSessionTest {
    @Test
    void ringBufferKeepsNewestSamplesInOrder() {
        PlayerSession session = new PlayerSession(UUID.randomUUID(), "Tester", 3);
        session.recordSample(sample(1));
        session.recordSample(sample(2));
        session.recordSample(sample(3));
        session.recordSample(sample(4));

        PlayerSession.PositionSample[] samples = session.snapshotSamples();
        assertEquals(3, samples.length);
        assertEquals(2, samples[0].tick());
        assertEquals(3, samples[1].tick());
        assertEquals(4, samples[2].tick());
        assertEquals(4, session.getLatestSample().tick());
    }

    @Test
    void resizingPreservesNewestSamples() {
        PlayerSession session = new PlayerSession(UUID.randomUUID(), "Tester", 4);
        for (int i = 1; i <= 4; i++) session.recordSample(sample(i));
        session.resize(2);

        PlayerSession.PositionSample[] samples = session.snapshotSamples();
        assertEquals(2, samples.length);
        assertEquals(3, samples[0].tick());
        assertEquals(4, samples[1].tick());
    }

    private static PlayerSession.PositionSample sample(long tick) {
        return new PlayerSession.PositionSample(tick, tick, 0, 0, 0, 0);
    }
}
