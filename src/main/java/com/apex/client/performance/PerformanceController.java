package com.apex.client.performance;

import com.apex.client.module.Module;
import com.apex.client.module.ModuleRegistry;

/** Frame-time telemetry and bounded workload policy for Apex-owned overlays only. */
public final class PerformanceController {
    private static long lastFrameNanos;
    private static long lastHudAnimationNanos;
    private static long measuredFrames;
    private static double averageFrameMillis = 16.6667;
    private PerformanceController() {}

    public static void recordFrame() {
        long now = System.nanoTime();
        if (lastFrameNanos != 0L) {
            double sample = (now - lastFrameNanos) / 1_000_000.0;
            if (sample >= 1.0 && sample <= 250.0) {
                averageFrameMillis += (sample - averageFrameMillis) * 0.08;
                measuredFrames++;
            }
        }
        lastFrameNanos = now;
    }

    public static double averageFrameMillis() { return averageFrameMillis; }
    public static boolean hasFrameSamples() { return measuredFrames >= 3; }
    public static double averageFps() {
        return !hasFrameSamples() || averageFrameMillis <= 0.0 ? 0.0 : 1000.0 / averageFrameMillis;
    }

    public static boolean shouldUpdateHudAnimations(long nowNanos) {
        if (!enabled("HUD Animation Throttling")) {
            lastHudAnimationNanos = nowNanos;
            return true;
        }
        if (lastHudAnimationNanos == 0L || nowNanos - lastHudAnimationNanos >= 33_333_333L) {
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
        double fps = averageFps();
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
            double fps = averageFps();
            if (fps < 30.0) cap = Math.min(cap, 96);
            else if (fps < 45.0) cap = Math.min(cap, 160);
        }
        return cap;
    }

    public static int blockTracerCap() {
        int cap = clamp(ModuleRegistry.blockTracerCap, 8, 128);
        if (enabled("Low-Impact Rendering")) cap = Math.min(cap, 16);
        if (enabled("Adaptive Workload") && hasFrameSamples()) {
            double fps = averageFps();
            if (fps < 30.0) cap = Math.min(cap, 12);
            else if (fps < 45.0) cap = Math.min(cap, 24);
            else if (fps < 60.0) cap = Math.min(cap, 48);
        }
        return cap;
    }

    public static int entityOverlayRange() {
        int range = enabled("Overlay Culling") ? clamp(ModuleRegistry.renderDistance, 8, 128) : 128;
        return enabled("Low-Impact Rendering") ? Math.min(range, 32) : range;
    }

    private static boolean enabled(String name) {
        Module module = ModuleRegistry.get(name);
        return module != null && module.enabled();
    }

    private static int clamp(int value, int min, int max) { return Math.max(min, Math.min(max, value)); }
}
