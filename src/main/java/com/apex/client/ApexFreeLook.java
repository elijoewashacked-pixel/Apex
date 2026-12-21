package com.apex.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;

/**
 * Independent camera look for Apex.
 *
 * The held key and optional toggle-state key drive the same camera state. Mouse
 * deltas are captured at Entity.turn, after Minecraft has applied its configured
 * sensitivity and invert-Y preference, so normal mouse settings remain authoritative.
 */
public final class ApexFreeLook {
    private enum State { INACTIVE, ACTIVE, RETURNING }

    private static KeyMapping key;
    private static KeyMapping toggleModeKey;
    private static State state = State.INACTIVE;
    private static boolean toggleLatched;

    private static float cameraYaw;
    private static float cameraPitch;
    private static float anchorYaw;
    private static float anchorPitch;
    private static float returnStartYaw;
    private static float returnStartPitch;
    private static long returnStartNanos;
    private static long returnDurationNanos;

    private ApexFreeLook() {}

    public static void register(KeyMapping.Category category) {
        key = KeyBindingHelper.registerKeyBinding(new KeyMapping(
                "key.apex.freelook",
                InputConstants.Type.KEYSYM,
                VisualSettings.freelookKeyCode,
                category
        ));
        toggleModeKey = KeyBindingHelper.registerKeyBinding(new KeyMapping(
                "key.apex.freelook_toggle",
                InputConstants.Type.KEYSYM,
                VisualSettings.freelookToggleKeyCode,
                category
        ));
    }

    public static boolean setKeyCode(int keyCode) {
        if (key == null || keyCode < 0
                || keyCode == VisualSettings.snaplookKeyCode
                || keyCode == VisualSettings.freelookToggleKeyCode) return false;
        VisualSettings.freelookKeyCode = keyCode;
        key.setKey(InputConstants.Type.KEYSYM.getOrCreate(keyCode));
        KeyMapping.resetMapping();
        stop();
        return true;
    }

    public static boolean setToggleKeyCode(int keyCode) {
        if (toggleModeKey == null || keyCode < 0
                || keyCode == VisualSettings.snaplookKeyCode
                || keyCode == VisualSettings.freelookKeyCode) return false;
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
        boolean canUse = client != null
                && VisualSettings.freelookEnabled
                && client.player != null
                && client.level != null
                && client.screen == null
                && client.isWindowActive()
                && !ApexSnapLook.isActive()
                && !ApexCinematicCamera.isPlaybackActive();
        if (!canUse) {
            stop();
            return;
        }

        while (toggleModeKey != null && toggleModeKey.consumeClick()) {
            toggleLatched = !toggleLatched;
        }

        boolean requested = (key != null && key.isDown()) || toggleLatched;
        if (requested) {
            if (state == State.INACTIVE) {
                anchorYaw = client.player.getYRot();
                anchorPitch = client.player.getXRot();
                cameraYaw = anchorYaw;
                cameraPitch = anchorPitch;
                state = State.ACTIVE;
            } else if (state == State.RETURNING) {
                // Re-pressing during the return eases out from the current camera pose.
                state = State.ACTIVE;
                returnStartNanos = 0L;
            }
        } else if (state == State.ACTIVE) {
            beginReturn();
        }

        updateReturn();
    }

    /** Returns true only while input should be redirected away from player rotation. */
    public static boolean captureTurn(Entity entity, double deltaYaw, double deltaPitch) {
        Minecraft client = Minecraft.getInstance();
        if (state != State.ACTIVE || client.player != entity || client.screen != null) return false;

        // MouseHandler has already applied the user's sensitivity and invert-Y settings.
        cameraYaw += (float) (deltaYaw * 0.15);
        cameraPitch += (float) (deltaPitch * 0.15);
        cameraPitch = Math.max(-90.0f, Math.min(90.0f, cameraPitch));

        if (VisualSettings.freelookLimitYaw) {
            float relativeYaw = wrapDegrees(cameraYaw - anchorYaw);
            float limit = Math.max(15.0f, Math.min(180.0f, VisualSettings.freelookYawLimit));
            relativeYaw = Math.max(-limit, Math.min(limit, relativeYaw));
            cameraYaw = anchorYaw + relativeYaw;
        }
        return true;
    }

    private static void beginReturn() {
        if (!VisualSettings.freelookSmoothReturn || VisualSettings.freelookReturnDuration <= 0.0f) {
            cameraYaw = anchorYaw;
            cameraPitch = anchorPitch;
            state = State.INACTIVE;
            return;
        }
        returnStartYaw = cameraYaw;
        returnStartPitch = cameraPitch;
        returnStartNanos = System.nanoTime();
        returnDurationNanos = Math.max(1L,
                (long) (Math.max(0.05f, Math.min(1.0f,
                        VisualSettings.freelookReturnDuration)) * 1_000_000_000L));
        state = State.RETURNING;
    }

    private static void updateReturn() {
        if (state != State.RETURNING) return;
        long elapsed = Math.max(0L, System.nanoTime() - returnStartNanos);
        float amount = Math.max(0.0f, Math.min(1.0f,
                elapsed / (float) Math.max(1L, returnDurationNanos)));
        // Smoothstep gives a soft start and stop without overshooting either angle.
        float eased = amount * amount * (3.0f - 2.0f * amount);
        float yawDelta = wrapDegrees(anchorYaw - returnStartYaw);
        cameraYaw = returnStartYaw + yawDelta * eased;
        cameraPitch = returnStartPitch + (anchorPitch - returnStartPitch) * eased;
        if (amount >= 1.0f) {
            cameraYaw = anchorYaw;
            cameraPitch = anchorPitch;
            state = State.INACTIVE;
            returnStartNanos = 0L;
        }
    }

    private static float wrapDegrees(float degrees) {
        float wrapped = degrees % 360.0f;
        if (wrapped >= 180.0f) wrapped -= 360.0f;
        if (wrapped < -180.0f) wrapped += 360.0f;
        return wrapped;
    }

    public static boolean isActive() {
        updateReturn();
        return state != State.INACTIVE;
    }

    public static float cameraYaw() {
        updateReturn();
        return cameraYaw;
    }

    public static float cameraPitch() {
        updateReturn();
        return cameraPitch;
    }

    /** Immediate reset is reserved for disabled state, screen focus loss, Snaplook and playback. */
    public static void stop() {
        state = State.INACTIVE;
        toggleLatched = false;
        returnStartNanos = 0L;
        returnDurationNanos = 0L;
    }
}
