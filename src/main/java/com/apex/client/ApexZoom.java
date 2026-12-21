package com.apex.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import org.lwjgl.glfw.GLFW;

import java.util.Locale;

/**
 * Hold-to-zoom using the same two-stage timing model as modern zoom mods:
 * advance the transition on client ticks, then interpolate previous/current
 * transition state with Minecraft's render tick progress for every rendered frame.
 *
 * The implementation stays in Minecraft's standard FOV pipeline and is renderer-neutral.
 */
public final class ApexZoom {
    private static final double TICK_SECONDS = 0.05;
    private static final double ZOOM_IN_SECONDS = 0.19;
    private static final double ZOOM_OUT_SECONDS = 0.22;

    private static KeyMapping key;
    private static float transitionStartFactor = 1.0f;
    private static float targetFactor = 1.0f;
    private static double previousProgress = 1.0;
    private static double progress = 1.0;
    private static boolean transitioning;

    private ApexZoom() {}

    public static void register(KeyMapping.Category category) {
        key = KeyBindingHelper.registerKeyBinding(new KeyMapping(
                "key.apex.zoom",
                InputConstants.Type.KEYSYM,
                GLFW.GLFW_KEY_C,
                category
        ));
    }

    /** Advances the zoom state once per client tick; rendering interpolates between these states. */
    public static void tick(Minecraft client) {
        if (client == null || client.player == null || client.level == null
                || client.screen != null || !client.isWindowActive()) {
            reset();
            return;
        }

        float requestedTarget = VisualSettings.zoomEnabled && key != null && key.isDown()
                ? clamp(VisualSettings.zoomStrength, 2.0f, 12.0f) : 1.0f;

        if (!VisualSettings.zoomSmooth) {
            transitionStartFactor = requestedTarget;
            targetFactor = requestedTarget;
            previousProgress = 1.0;
            progress = 1.0;
            transitioning = false;
            return;
        }

        if (Math.abs(requestedTarget - targetFactor) > 0.001f) {
            // Preserve the exact currently displayed magnification when the key is
            // pressed/released mid-transition, instead of jumping to an old endpoint.
            float current = factor(1.0f);
            transitionStartFactor = current;
            targetFactor = requestedTarget;
            previousProgress = 0.0;
            progress = 0.0;
            transitioning = Math.abs(current - requestedTarget) > 0.001f;
        }

        if (transitioning) {
            previousProgress = progress;
            double duration = targetFactor > transitionStartFactor
                    ? ZOOM_IN_SECONDS : ZOOM_OUT_SECONDS;
            progress = Math.min(1.0, progress + TICK_SECONDS / duration);
            if (progress >= 1.0) {
                transitionStartFactor = targetFactor;
                previousProgress = 1.0;
                progress = 1.0;
                transitioning = false;
            }
        }
    }

    /**
     * Scales mouse-look input smoothly with the current magnification.
     * At 1x the player's normal sensitivity is unchanged; at full zoom the
     * configured zoom sensitivity is applied. The same curve is used while
     * zooming out, so sensitivity returns smoothly instead of snapping.
     */
    public static float mouseSensitivityScale() {
        if (!isZoomActive()) return 1.0f;
        float maximum = clamp(VisualSettings.zoomStrength, 2.0f, 12.0f);
        float current = Math.max(1.0f, factor(1.0f));
        float amount = clamp((current - 1.0f) / (maximum - 1.0f), 0.0f, 1.0f);
        float fullZoomSensitivity = clamp(VisualSettings.zoomSensitivity, 0.10f, 1.0f);
        return 1.0f + (fullZoomSensitivity - 1.0f) * amount;
    }

    public static boolean isZoomActive() {
        Minecraft client = Minecraft.getInstance();
        if (client.player == null || client.level == null
                || client.screen != null || !client.isWindowActive()) {
            return false;
        }
        return transitioning || targetFactor > 1.001f || transitionStartFactor > 1.001f;
    }

    /**
     * Calculates magnification at the current rendered frame. Minecraft supplies
     * tickProgress in [0, 1], so the zoom is not visually quantized to 20 updates/sec.
     */
    public static float factor(float tickProgress) {
        if (!VisualSettings.zoomSmooth) return targetFactor;
        return factorAtProgress((double) clamp(tickProgress, 0.0f, 1.0f));
    }

    /**
     * Internal frame-progress calculation. Kept under a distinct name so the
     * public float API cannot accidentally resolve back to itself via overloads.
     */
    private static float factorAtProgress(double tickProgress) {
        if (!transitioning && progress >= 1.0) return targetFactor;

        double interpolated = previousProgress
                + (progress - previousProgress) * Math.max(0.0, Math.min(1.0, tickProgress));
        double t = Math.max(0.0, Math.min(1.0, interpolated));

        // Quintic smootherstep: zero velocity and acceleration at both ends.
        double eased = t * t * t * (t * (t * 6.0 - 15.0) + 10.0);
        double startLog = Math.log(Math.max(1.0, transitionStartFactor));
        double targetLog = Math.log(Math.max(1.0, targetFactor));
        return (float) Math.exp(startLog + (targetLog - startLog) * eased);
    }

    private static void reset() {
        transitionStartFactor = 1.0f;
        targetFactor = 1.0f;
        previousProgress = 1.0;
        progress = 1.0;
        transitioning = false;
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

    private static double clamp(double value, double min, double max) {
        return Math.max(min, Math.min(max, value));
    }
}
