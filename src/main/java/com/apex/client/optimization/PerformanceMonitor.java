package com.apex.client.optimization;

import net.minecraft.client.Minecraft;

/** Lightweight client FPS sampler for the performance page. */
public final class PerformanceMonitor {
    private static final int CAPACITY = 60;
    private static final long SAMPLE_INTERVAL_NANOS = 500_000_000L;
    private static final int[] SAMPLES = new int[CAPACITY];

    private static int nextIndex;
    private static int count;
    private static int latestFps;
    private static int averageFps;
    private static int minimumFps;
    private static int maximumFps;
    private static long nextSampleNanos;

    private PerformanceMonitor() {}

    public static void tick(Minecraft client) {
        long now = System.nanoTime();
        if (client.player == null || client.level == null) {
            latestFps = 0;
            nextSampleNanos = now + SAMPLE_INTERVAL_NANOS;
            return;
        }
        // Freeze the displayed reading and history while menus are open so the
        // dashboard measures in-world play rather than its own rendering cost.
        if (client.screen != null || client.isPaused()) {
            nextSampleNanos = now + SAMPLE_INTERVAL_NANOS;
            return;
        }
        latestFps = Math.max(0, client.getFps());
        if (now < nextSampleNanos) return;
        nextSampleNanos = now + SAMPLE_INTERVAL_NANOS;
        if (latestFps <= 0) return;

        SAMPLES[nextIndex] = latestFps;
        nextIndex = (nextIndex + 1) % CAPACITY;
        count = Math.min(CAPACITY, count + 1);
        updateStatistics();
    }

    public static int latestFps() {
        return latestFps;
    }

    public static int sampleCount() {
        return count;
    }

    /** Returns a sample from oldest to newest. */
    public static int sampleAt(int chronologicalIndex) {
        if (chronologicalIndex < 0 || chronologicalIndex >= count) return 0;
        int oldest = (nextIndex - count + CAPACITY) % CAPACITY;
        return SAMPLES[(oldest + chronologicalIndex) % CAPACITY];
    }

    public static int averageFps() {
        return averageFps;
    }

    public static int minimumFps() {
        return minimumFps;
    }

    public static int maximumFps() {
        return maximumFps;
    }

    private static void updateStatistics() {
        if (count == 0) {
            averageFps = 0;
            minimumFps = 0;
            maximumFps = 0;
            return;
        }
        long total = 0L;
        int min = Integer.MAX_VALUE;
        int max = 0;
        for (int i = 0; i < count; i++) {
            int sample = sampleAt(i);
            total += sample;
            min = Math.min(min, sample);
            max = Math.max(max, sample);
        }
        averageFps = (int) Math.round(total / (double) count);
        minimumFps = min;
        maximumFps = max;
    }
}

    public static int minimumFps() {
        if (count == 0) return 0;
        int minimum = Integer.MAX_VALUE;
        for (int i = 0; i < count; i++) minimum = Math.min(minimum, sampleAt(i));
        return minimum;
    }

    public static int maximumFps() {
        if (count == 0) return 0;
        int maximum = 0;
        for (int i = 0; i < count; i++) maximum = Math.max(maximum, sampleAt(i));
        return maximum;
    }
}
