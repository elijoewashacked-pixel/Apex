package com.apex.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import org.lwjgl.glfw.GLFW;

import java.util.Locale;

/**
 * Hold-to-zoom behavior implemented through Minecraft's standard FOV pipeline.
 * This remains independent of the active graphics API and never changes player state.
 */
public final class ApexZoom {
    private static KeyMapping key;
    private static float currentFactor = 1.0f;
    private static long lastTickNanos;

    private ApexZoom() {}

    public static void register(KeyMapping.Category category) {
        key = KeyBindingHelper.registerKeyBinding(new KeyMapping(
                "key.apex.zoom",
                InputConstants.Type.KEYSYM,
                GLFW.GLFW_KEY_C,
                category
        ));
    }

    public static void tick(Minecraft client) {
        if (client == null || client.player == null || client.level == null
                || client.screen != null || !client.isWindowActive()) {
            currentFactor = 1.0f;
            lastTickNanos = 0L;
            return;
        }

        float target = VisualSettings.zoomEnabled && key != null && key.isDown()
                ? clamp(VisualSettings.zoomStrength, 2.0f, 12.0f) : 1.0f;
        if (!VisualSettings.zoomSmooth) {
            currentFactor = target;
            lastTickNanos = System.nanoTime();
            return;
        }

        long now = System.nanoTime();
        float deltaSeconds = lastTickNanos == 0L ? 0.05f
                : Math.max(0.0f, Math.min(0.1f, (now - lastTickNanos) / 1_000_000_000.0f));
        lastTickNanos = now;

        // Exponential easing keeps the transition consistent at different tick rates.
        float blend = 1.0f - (float) Math.exp(-deltaSeconds / 0.085f);
        currentFactor += (target - currentFactor) * blend;
        if (Math.abs(target - currentFactor) < 0.004f) currentFactor = target;
    }

    public static boolean isZoomActive() {
        Minecraft client = Minecraft.getInstance();
        return currentFactor > 1.001f && client.player != null && client.level != null
                && client.screen == null && client.isWindowActive();
    }

    public static float factor() {
        return currentFactor;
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
