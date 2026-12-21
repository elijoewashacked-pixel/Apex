package com.apex.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import org.lwjgl.glfw.GLFW;

import java.util.Locale;

/**
 * Hold-to-zoom behavior implemented through Minecraft's standard FOV pipeline.
 *
 * The key state is sampled on the client tick, but the optical transition is evaluated
 * when the renderer requests the FOV. This avoids the visible 20 Hz stepping caused by
 * advancing the zoom only once per game tick.
 */
public final class ApexZoom {
    private static final long ZOOM_IN_DURATION_NANOS = 190_000_000L;
    private static final long ZOOM_OUT_DURATION_NANOS = 220_000_000L;

    private static KeyMapping key;
    private static float currentFactor = 1.0f;
    private static float transitionStartFactor = 1.0f;
    private static float targetFactor = 1.0f;
    private static long transitionStartedNanos;
    private static long transitionDurationNanos = ZOOM_IN_DURATION_NANOS;

    private ApexZoom() {}

    public static void register(KeyMapping.Category category) {
        key = KeyBindingHelper.registerKeyBinding(new KeyMapping(
                "key.apex.zoom",
                InputConstants.Type.KEYSYM,
                GLFW.GLFW_KEY_C,
                category
        ));
    }

    /**
     * Samples input and changes the animation target. Actual interpolation is frame-driven
     * by factor(), which is called from Minecraft's FOV render path.
     */
    public static void tick(Minecraft client) {
        if (client == null || client.player == null || client.level == null
                || client.screen != null || !client.isWindowActive()) {
            reset();
            return;
        }

        float requestedTarget = VisualSettings.zoomEnabled && key != null && key.isDown()
                ? clamp(VisualSettings.zoomStrength, 2.0f, 12.0f) : 1.0f;

        if (!VisualSettings.zoomSmooth) {
            currentFactor = requestedTarget;
            transitionStartFactor = requestedTarget;
            targetFactor = requestedTarget;
            transitionStartedNanos = 0L;
            return;
        }

        if (Math.abs(requestedTarget - targetFactor) > 0.001f) {
            long now = System.nanoTime();
            float current = updateTransition(now);
            transitionStartFactor = current;
            targetFactor = requestedTarget;
            transitionStartedNanos = now;
            transitionDurationNanos = requestedTarget > current
                    ? ZOOM_IN_DURATION_NANOS : ZOOM_OUT_DURATION_NANOS;
        }
    }

    public static boolean isZoomActive() {
        Minecraft client = Minecraft.getInstance();
        if (client.player == null || client.level == null
                || client.screen != null || !client.isWindowActive()) {
            return false;
        }
        updateTransition(System.nanoTime());
        // Keep the FOV hook active from the first frame of zoom-in, even before
        // the interpolated magnification crosses the small visual-change threshold.
        return currentFactor > 1.001f || targetFactor > 1.001f;
    }

    /**
     * Returns the current magnification, updating it at render-frame frequency.
     * A quintic smoothstep starts and ends with zero velocity; logarithmic interpolation
     * makes each part of the magnification range feel proportionally consistent.
     */
    public static float factor() {
        return updateTransition(System.nanoTime());
    }

    private static float updateTransition(long now) {
        if (transitionStartedNanos == 0L) return currentFactor;

        long elapsed = Math.max(0L, now - transitionStartedNanos);
        float progress = Math.min(1.0f, elapsed / (float) transitionDurationNanos);
        if (progress >= 1.0f) {
            currentFactor = targetFactor;
            transitionStartFactor = targetFactor;
            transitionStartedNanos = 0L;
            return currentFactor;
        }

        float eased = progress * progress * progress
                * (progress * (progress * 6.0f - 15.0f) + 10.0f);
        double startLog = Math.log(Math.max(1.0f, transitionStartFactor));
        double targetLog = Math.log(Math.max(1.0f, targetFactor));
        currentFactor = (float) Math.exp(startLog + (targetLog - startLog) * eased);
        return currentFactor;
    }

    private static void reset() {
        currentFactor = 1.0f;
        transitionStartFactor = 1.0f;
        targetFactor = 1.0f;
        transitionStartedNanos = 0L;
        transitionDurationNanos = ZOOM_IN_DURATION_NANOS;
    }

    public static String keyLabel() {
        return key == null ? "C" : key.getTranslatedKeyMessage().getString().toUpperCase(Locale.ROOT);
    }

    public static void setKeyCode(int keyCode) {
        if (key == null || keyCode < 0) return;
        key.setKey(InputConstants.Type.KEYSYM.getOrCreate(keyCode));
        KeyMapping.resetMapping();
    }

    private static float clamp(float value, float min, float max) {
        return Math.max(min, Math.min(max, value));
    }
}
