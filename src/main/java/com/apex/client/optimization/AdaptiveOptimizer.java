package com.apex.client.optimization;

import com.apex.client.VisualSettings;
import net.minecraft.client.Minecraft;

/**
 * Gently adjusts the vanilla render distance when FPS stays outside a configured band.
 * It never changes settings while a screen is open and is disabled by default.
 */
public final class AdaptiveOptimizer {
    private static final int UNLIMITED_FPS_OPTION = 260;
    private static final long SAMPLE_INTERVAL_NANOS = 1_000_000_000L;
    private static final long LOW_FPS_HOLD_NANOS = 2_500_000_000L;
    private static final long HIGH_FPS_HOLD_NANOS = 8_000_000_000L;
    private static final long CHANGE_COOLDOWN_NANOS = 8_000_000_000L;

    private static long nextSampleNanos;
    private static long lowFpsSinceNanos;
    private static long highFpsSinceNanos;
    private static long lastChangeNanos;

    private AdaptiveOptimizer() {}

    public static void tick(Minecraft client) {
        if (!VisualSettings.adaptiveRenderDistance || client.player == null
                || client.level == null || client.screen != null || client.isPaused()) {
            resetWindows();
            return;
        }

        long now = System.nanoTime();
        if (now < nextSampleNanos) return;
        nextSampleNanos = now + SAMPLE_INTERVAL_NANOS;

        int target = VisualSettings.adaptiveTargetFps;
        int fpsLimit = client.options.framerateLimit().get();
        boolean cappedBelowTarget = fpsLimit != UNLIMITED_FPS_OPTION && fpsLimit < target - 15;
        // A display sync or a lower explicit cap can hold FPS below the target
        // even when the GPU has spare capacity. Do not reduce view distance for that.
        if (client.options.enableVsync().get() || cappedBelowTarget) {
            resetWindows();
            return;
        }

        int fps = client.getFps();
        if (fps < target - 15) {
            if (lowFpsSinceNanos == 0L) lowFpsSinceNanos = now;
            highFpsSinceNanos = 0L;
            if (now - lowFpsSinceNanos >= LOW_FPS_HOLD_NANOS
                    && now - lastChangeNanos >= CHANGE_COOLDOWN_NANOS) {
                adjustRenderDistance(client, -1, now);
            }
        } else if (fps > target + 20) {
            if (highFpsSinceNanos == 0L) highFpsSinceNanos = now;
            lowFpsSinceNanos = 0L;
            if (now - highFpsSinceNanos >= HIGH_FPS_HOLD_NANOS
                    && now - lastChangeNanos >= CHANGE_COOLDOWN_NANOS) {
                adjustRenderDistance(client, 1, now);
            }
        } else {
            lowFpsSinceNanos = 0L;
            highFpsSinceNanos = 0L;
        }
    }

    private static void adjustRenderDistance(Minecraft client, int direction, long now) {
        int current = client.options.renderDistance().get();
        int minimum = VisualSettings.adaptiveMinRenderDistance;
        int maximum = VisualSettings.adaptiveMaxRenderDistance;
        int next = Math.max(minimum, Math.min(maximum, current + direction));
        lowFpsSinceNanos = 0L;
        highFpsSinceNanos = 0L;
        if (next == current) return;

        client.options.renderDistance().set(next);
        client.options.save();
        lastChangeNanos = now;
    }

    private static void resetWindows() {
        lowFpsSinceNanos = 0L;
        highFpsSinceNanos = 0L;
        nextSampleNanos = 0L;
    }
}
