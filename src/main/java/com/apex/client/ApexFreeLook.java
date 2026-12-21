package com.apex.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;

/**
 * Hold-to-look freelook. The local player's body rotation is kept unchanged while
 * the render camera follows mouse input independently.
 */
public final class ApexFreeLook {
    private static KeyMapping key;
    private static boolean active;
    private static float cameraYaw;
    private static float cameraPitch;

    private ApexFreeLook() {}

    public static void register(KeyMapping.Category category) {
        key = KeyBindingHelper.registerKeyBinding(new KeyMapping(
                "key.apex.freelook",
                InputConstants.Type.KEYSYM,
                VisualSettings.freelookKeyCode,
                category
        ));
    }

    public static boolean setKeyCode(int keyCode) {
        if (key == null || keyCode < 0 || keyCode == VisualSettings.snaplookKeyCode) return false;
        VisualSettings.freelookKeyCode = keyCode;
        key.setKey(InputConstants.Type.KEYSYM.getOrCreate(keyCode));
        KeyMapping.resetMapping();
        stop();
        return true;
    }

    public static String keyLabel() {
        return key == null ? "LEFT ALT" : key.getTranslatedKeyMessage().getString();
    }

    public static void tick(Minecraft client) {
        if (ApexCinematicCamera.isPlaybackActive()) {
            stop();
            return;
        }
        boolean shouldBeActive = VisualSettings.freelookEnabled
                && key != null && key.isDown()
                && !ApexSnapLook.isActive()
                && client.player != null
                && client.level != null
                && client.screen == null
                && !client.options.getCameraType().isFirstPerson()
                && client.isWindowActive();

        if (shouldBeActive && !active) {
            cameraYaw = client.player.getYRot();
            cameraPitch = client.player.getXRot();
            active = true;
        } else if (!shouldBeActive && active) {
            stop();
        }
    }

    /** Returns true when the mouse turn should be consumed instead of rotating the player. */
    public static boolean captureTurn(Entity entity, double deltaYaw, double deltaPitch) {
        Minecraft client = Minecraft.getInstance();
        if (!active || client.player != entity || client.screen != null) return false;

        cameraYaw += (float) (deltaYaw * 0.15);
        cameraPitch += (float) (deltaPitch * 0.15);
        cameraPitch = Math.max(-90.0f, Math.min(90.0f, cameraPitch));
        return true;
    }

    public static boolean isActive() {
        return active;
    }

    public static float cameraYaw() {
        return cameraYaw;
    }

    public static float cameraPitch() {
        return cameraPitch;
    }

    public static void stop() {
        active = false;
    }
}
