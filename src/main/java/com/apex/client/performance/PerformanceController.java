package com.apex.client.performance;

import com.apex.client.module.Module;
import com.apex.client.module.ModuleRegistry;

import java.util.Arrays;

/** Frame-time telemetry and bounded workload policy for Apex-owned overlays only. */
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

    /** Called once per HUD render frame. Keeps fixed-size history and avoids per-frame allocation. */
    public static void recordFrame() {
        long now = System.nanoTime();
        if (lastFrameNanos != 0L) {
            double sample = (now - lastFrameNanos) / 1_000_000.0;
            if (Double.isFinite(sample) && sample >= 0.25 && sample <= 10_000.0) {
                // Keep the adaptive controller stable while still retaining long hitches
                // in the percentile and worst-frame telemetry.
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

    /** Approximation of 1% low FPS from the slowest one percent of the rolling frame history. */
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
            long timestamp = stutterTimestamps[i];
            if (timestamp >= cutoff) recent++;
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
     * Controls only Apex-owned HUD animation cadence. It never changes Minecraft's
     * world renderer, simulation tick rate, input, networking, or other mods.
     */
    public static boolean shouldUpdateHudAnimations(long nowNanos) {
        long interval = 0L;
        if (enabled("HUD Animation Throttling")) interval = 33_333_333L; // 30 Hz cap
        if (enabled("Low-Impact Rendering")) interval = Math.max(interval, 50_000_000L); // 20 Hz cap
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

    public static int scanSectionsPerTick() {
        if (!enabled("Block Scan Optimizer")) return 12;
        int budget = clamp(ModuleRegistry.blockScanSectionsPerTick, 2, 32);
        if (enabled("Low-Impact Rendering")) budget = Math.min(budget, 4);
        if (!enabled("Adaptive Workload") || !hasFrameSamples()) return budget;
        double fps = adaptiveFps();
        if (fps < 25.0) return Math.min(budget, 3);
        if (fps < 40.0) return Math.min(budget, 5);
        if (fps < 55.0) return Math.min(budget, 8);
        if (fps > 144.0) return Math.min(32, budget + 8);
        if (fps > 120.0) return Math.min(28, budget + 4);
        if (fps > 90.0) return Math.min(24, budget + 2);
        return budget;
    }

    public static int blockTargetCap() {
        int cap = clamp(ModuleRegistry.blockTargetCap, 32, 512);
        if (enabled("Low-Impact Rendering")) cap = Math.min(cap, 96);
        if (enabled("Adaptive Workload") && hasFrameSamples()) {
            double fps = adaptiveFps();
            if (fps < 30.0) cap = Math.min(cap, 96);
            else if (fps < 45.0) cap = Math.min(cap, 160);
        }
        return cap;
    }

    public static int blockTracerCap() {
        int cap = clamp(ModuleRegistry.blockTracerCap, 8, 128);
        if (enabled("Low-Impact Rendering")) cap = Math.min(cap, 16);
        if (enabled("Adaptive Workload") && hasFrameSamples()) {
            double fps = adaptiveFps();
            if (fps < 30.0) cap = Math.min(cap, 12);
            else if (fps < 45.0) cap = Math.min(cap, 24);
            else if (fps < 60.0) cap = Math.min(cap, 48);
        }
        return cap;
    }

    public static int entityOverlayRange() {
        int range = enabled("Overlay Culling")
                ? clamp(ModuleRegistry.renderDistance, 8, 128) : 128;
        return enabled("Low-Impact Rendering") ? Math.min(range, 32) : range;
    }

    private static boolean enabled(String name) {
        Module module = ModuleRegistry.get(name);
        return module != null && module.enabled();
    }

    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }
}
