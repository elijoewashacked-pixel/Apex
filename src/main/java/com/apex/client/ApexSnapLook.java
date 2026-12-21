package com.apex.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;

/**
 * Hold-to-Snaplook: temporarily switches to third-person back while leaving
 * normal player mouse rotation untouched. Releasing the key restores the
 * perspective that was active before Snaplook started.
 *
 * Snaplook is independent from Freelook. If Freelook is already active,
 * Snaplook waits; if Snaplook is active, Freelook does not start.
 */
public final class ApexSnapLook {
    private static KeyMapping key;
    private static boolean active;
    private static CameraType previousCameraType;

    private ApexSnapLook() {}

    public static void register(KeyMapping.Category category) {
        key = KeyBindingHelper.registerKeyBinding(new KeyMapping(
                "key.apex.snaplook",
                InputConstants.Type.KEYSYM,
                VisualSettings.snaplookKeyCode,
                category
        ));
    }

    public static boolean setKeyCode(int keyCode) {
        if (key == null || keyCode < 0
                || keyCode == VisualSettings.freelookKeyCode
                || keyCode == VisualSettings.freelookToggleKeyCode
                || keyCode == VisualSettings.freecamKeyCode
                || keyCode == VisualSettings.freecamMovementKeyCode) return false;
        VisualSettings.snaplookKeyCode = keyCode;
        key.setKey(InputConstants.Type.KEYSYM.getOrCreate(keyCode));
        KeyMapping.resetMapping();
        stop(Minecraft.getInstance());
        return true;
    }

    public static String keyLabel() {
        return key == null ? "RIGHT ALT" : key.getTranslatedKeyMessage().getString();
    }

    public static void tick(Minecraft client) {
        boolean shouldBeActive = VisualSettings.snaplookEnabled
                && key != null && key.isDown()
                && !ApexFreeLook.isActive()
                && !ApexFreecam.isActive()
                && !ApexCinematicCamera.isPlaybackActive()
                && client != null
                && client.player != null
                && client.level != null
                && client.screen == null
                && client.isWindowActive();

        if (shouldBeActive && !active) {
            previousCameraType = client.options.getCameraType();
            client.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            active = true;
        } else if (!shouldBeActive && active) {
            stop(client);
        }
    }

    public static boolean isActive() {
        return active;
    }

    public static void stop(Minecraft client) {
        if (!active) return;
        if (client != null && previousCameraType != null
                && client.options.getCameraType() == CameraType.THIRD_PERSON_BACK) {
            client.options.setCameraType(previousCameraType);
        }
        previousCameraType = null;
        active = false;
    }
}
