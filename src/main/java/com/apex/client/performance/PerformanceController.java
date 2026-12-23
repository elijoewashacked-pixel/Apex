package com.apex.client.performance;

import com.apex.client.module.Module;
import com.apex.client.module.ModuleRegistry;

import java.util.Arrays;

/**
 * Fixed-size telemetry and adaptive scheduling for Apex-owned HUD work only.
 * This controller never changes Minecraft's world renderer, simulation,
 * networking, input, or another mod's workload.
 */
public final class PerformanceController {
    private static final int FRAME_HISTORY_SIZE = 512;
    private static final int STUTTER_HISTORY_SIZE = 128;
    private static final long METRICS_REFRESH_NANOS = 500_000_000L;
    private static final long STUTTER_WINDOW_NANOS = 60_000_000_000L;
    private static final double STUTTER_THRESHOLD_MS = 50.0;

    private static final double[] frameSamples = new double[FRAME_HISTORY_SIZE];
    private static final double[] sortedScratch = new double[FRAME_HISTORY_SIZE];
    private static final long[] stutterTimestamps = new long[STUTTER_HISTORY_SIZE];

    private static long lastFrameNanos;
    private static long lastHudAnimationNanos;
    private static long lastMetricsRefreshNanos;
    private static long measuredFrames;
    private static int frameSampleCount;
    private static int frameSampleCursor;
    private static int stutterCount;
    private static int stutterCursor;
    private static double averageFrameMillis = 16.6667;
    private static double onePercentLowFps;
    private static double worstFrameMillis;

    private PerformanceController() {}

    /** Skip the interval around a paused/debug screen instead of counting it as a game hitch. */
    public static void resetFrameBaseline() {
        lastFrameNanos = 0L;
    }

    /** Called from Apex HUD only. Fixed arrays avoid per-frame allocation. */
    public static void recordFrame() {
        long now = System.nanoTime();
        if (lastFrameNanos != 0L) {
            double sample = (now - lastFrameNanos) / 1_000_000.0;
            if (Double.isFinite(sample) && sample >= 0.25 && sample <= 10_000.0) {
                double controllerSample = Math.max(1.0, Math.min(250.0, sample));
                averageFrameMillis += (controllerSample - averageFrameMillis) * 0.08;

                frameSamples[frameSampleCursor] = sample;
                frameSampleCursor = (frameSampleCursor + 1) % FRAME_HISTORY_SIZE;
                frameSampleCount = Math.min(FRAME_HISTORY_SIZE, frameSampleCount + 1);
                measuredFrames++;

                if (sample >= STUTTER_THRESHOLD_MS) {
                    stutterTimestamps[stutterCursor] = now;
                    stutterCursor = (stutterCursor + 1) % STUTTER_HISTORY_SIZE;
                    stutterCount = Math.min(STUTTER_HISTORY_SIZE, stutterCount + 1);
                }

                if (lastMetricsRefreshNanos == 0L
                        || now - lastMetricsRefreshNanos >= METRICS_REFRESH_NANOS) {
                    refreshRollingMetrics(now);
                }
            }
        }
        lastFrameNanos = now;
    }

    private static void refreshRollingMetrics(long now) {
        if (frameSampleCount == 0) return;
        System.arraycopy(frameSamples, 0, sortedScratch, 0, frameSampleCount);
        Arrays.sort(sortedScratch, 0, frameSampleCount);

        int percentileIndex = Math.max(0,
                Math.min(frameSampleCount - 1, (int) Math.ceil(frameSampleCount * 0.99) - 1));
        double percentileFrameMillis = sortedScratch[percentileIndex];
        onePercentLowFps = percentileFrameMillis <= 0.0 ? 0.0 : 1000.0 / percentileFrameMillis;
        worstFrameMillis = sortedScratch[frameSampleCount - 1];
        lastMetricsRefreshNanos = now;
    }

    public static double averageFrameMillis() { return averageFrameMillis; }

    public static boolean hasFrameSamples() { return measuredFrames >= 3; }

    public static double averageFps() {
        return !hasFrameSamples() || averageFrameMillis <= 0.0
                ? 0.0 : 1000.0 / averageFrameMillis;
    }

    /** Approximation from the slowest one percent of the fixed rolling frame history. */
    public static double onePercentLowFps() {
        return hasFrameSamples() ? onePercentLowFps : 0.0;
    }

    public static double worstFrameMillis() {
        return hasFrameSamples() ? worstFrameMillis : 0.0;
    }

    public static int stuttersLastMinute() {
        long cutoff = System.nanoTime() - STUTTER_WINDOW_NANOS;
        int recent = 0;
        for (int i = 0; i < stutterCount; i++) {
            if (stutterTimestamps[i] >= cutoff) recent++;
        }
        return recent;
    }

    private static double adaptiveFps() {
        double average = averageFps();
        double low = onePercentLowFps();
        if (!hasFrameSamples() || low <= 0.0) return average;
        return Math.min(average, low);
    }

    /**
     * Selects only the Apex HUD animation update interval. A slower interval
     * reduces Apex overlay work while preserving the Minecraft game frame.
     */
    public static boolean shouldUpdateHudAnimations(long nowNanos) {
        long interval = 0L;
        if (enabled("HUD Animation Throttling")) interval = 33_333_333L; // 30 updates/s
        if (enabled("Low-Impact Rendering")) interval = Math.max(interval, 50_000_000L); // 20 updates/s
        if (enabled("Adaptive Workload") && hasFrameSamples()) {
            double fps = adaptiveFps();
            long adaptiveInterval = fps < 30.0 ? 100_000_000L
                    : fps < 45.0 ? 66_666_667L
                    : fps < 60.0 ? 50_000_000L
                    : fps > 120.0 ? 16_666_667L : 33_333_333L;
            interval = Math.max(interval, adaptiveInterval);
        }

        if (interval == 0L) {
            lastHudAnimationNanos = nowNanos;
            return true;
        }
        if (lastHudAnimationNanos == 0L || nowNanos - lastHudAnimationNanos >= interval) {
            lastHudAnimationNanos = nowNanos;
            return true;
        }
        return false;
    }

    private static boolean enabled(String name) {
        Module module = ModuleRegistry.get(name);
        return module != null && module.enabled();
    }
}
