package com.apex.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;

/** Detached camera look whose release immediately restores the player's live rotation. */
public final class ApexFreeLook {
    private enum State { INACTIVE, ACTIVE }
    private static KeyMapping key;
    private static KeyMapping toggleModeKey;
    private static State state = State.INACTIVE;
    private static boolean toggleLatched;
    private static float cameraYaw;
    private static float cameraPitch;
    private static float anchorYaw;

    private ApexFreeLook() {}

    public static void register(KeyMapping.Category category) {
        key = KeyBindingHelper.registerKeyBinding(new KeyMapping(
                "key.apex.freelook", InputConstants.Type.KEYSYM,
                VisualSettings.freelookKeyCode, category));
        toggleModeKey = KeyBindingHelper.registerKeyBinding(new KeyMapping(
                "key.apex.freelook_toggle", InputConstants.Type.KEYSYM,
                VisualSettings.freelookToggleKeyCode, category));
    }

    public static boolean setKeyCode(int keyCode) {
        if (key == null || keyCode < 0 || keyCode == VisualSettings.snaplookKeyCode
                || keyCode == VisualSettings.freelookToggleKeyCode
                || keyCode == VisualSettings.freecamKeyCode
                || keyCode == VisualSettings.freecamMovementKeyCode) return false;
        VisualSettings.freelookKeyCode = keyCode;
        key.setKey(InputConstants.Type.KEYSYM.getOrCreate(keyCode));
        KeyMapping.resetMapping();
        stop();
        return true;
    }

    public static boolean setToggleKeyCode(int keyCode) {
        if (toggleModeKey == null || keyCode < 0 || keyCode == VisualSettings.snaplookKeyCode
                || keyCode == VisualSettings.freelookKeyCode
                || keyCode == VisualSettings.freecamKeyCode
                || keyCode == VisualSettings.freecamMovementKeyCode) return false;
        VisualSettings.freelookToggleKeyCode = keyCode;
        toggleModeKey.setKey(InputConstants.Type.KEYSYM.getOrCreate(keyCode));
        KeyMapping.resetMapping();
        stop();
        return true;
    }

    public static String keyLabel() {
        return key == null ? "LEFT ALT" : key.getTranslatedKeyMessage().getString();
    }

    public static String toggleKeyLabel() {
        return toggleModeKey == null ? "RIGHT CONTROL" : toggleModeKey.getTranslatedKeyMessage().getString();
    }

    public static void tick(Minecraft client) {
        boolean canUse = client != null && VisualSettings.freelookEnabled
                && client.player != null && client.level != null
                && client.screen == null && client.isWindowActive()
                && !ApexSnapLook.isActive() && !ApexFreecam.isActive()
                && !ApexCinematicCamera.isPlaybackActive();
        if (!canUse) {
            stop();
            return;
        }
        while (toggleModeKey != null && toggleModeKey.consumeClick()) toggleLatched = !toggleLatched;
        boolean requested = (key != null && key.isDown()) || toggleLatched;
        if (requested && state == State.INACTIVE) {
            anchorYaw = client.player.getYRot();
            cameraYaw = anchorYaw;
            cameraPitch = client.player.getXRot();
            state = State.ACTIVE;
        } else if (!requested && state == State.ACTIVE) {
            stop();
        }
    }

    public static boolean captureTurn(Entity entity, double deltaYaw, double deltaPitch) {
        Minecraft client = Minecraft.getInstance();
        if (state != State.ACTIVE || client.player != entity || client.screen != null) return false;
        cameraYaw += (float) (deltaYaw * 0.15);
        cameraPitch = Math.max(-90.0f, Math.min(90.0f, cameraPitch + (float) (deltaPitch * 0.15)));
        if (VisualSettings.freelookLimitYaw) {
            float relativeYaw = wrapDegrees(cameraYaw - anchorYaw);
            float limit = Math.max(15.0f, Math.min(180.0f, VisualSettings.freelookYawLimit));
            cameraYaw = anchorYaw + Math.max(-limit, Math.min(limit, relativeYaw));
        }
        return true;
    }

    private static float wrapDegrees(float degrees) {
        float wrapped = degrees % 360.0f;
        if (wrapped >= 180.0f) wrapped -= 360.0f;
        if (wrapped < -180.0f) wrapped += 360.0f;
        return wrapped;
    }

    public static boolean isActive() { return state == State.ACTIVE; }
    public static float cameraYaw() { return cameraYaw; }
    public static float cameraPitch() { return cameraPitch; }

    /** Immediate reset. Rendering falls back to the player's current camera rotation. */
    public static void stop() {
        state = State.INACTIVE;
        toggleLatched = false;
    }
}
