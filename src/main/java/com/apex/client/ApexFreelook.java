package com.apex.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import org.lwjgl.glfw.GLFW;

/**
 * Original, client-only Freelook controller.
 *
 * Only MouseHandler's final LocalPlayer.turn call is redirected while active.
 * The local player's actual yaw/pitch are never written by this feature.
 */
public final class ApexFreelook {
    private static final long FAST_RETURN_NANOS = 150_000_000L;
    private static final long SMOOTH_RETURN_NANOS = 225_000_000L;

    private static KeyMapping key;
    private static boolean active;
    private static boolean toggleLatch;
    private static boolean suppressHoldUntilRelease;
    private static boolean returning;

    private static CameraType originalCameraType;
    private static CameraType pendingCameraType;
    private static Entity owner;
    private static Level ownerLevel;
    private static Entity returnOwner;
    private static Level returnLevel;

    private static float cameraYaw;
    private static float cameraPitch;
    private static float previousCameraYaw;
    private static float previousCameraPitch;

    private static float returnStartYaw;
    private static float returnStartPitch;
    private static float returnTargetYaw;
    private static float returnTargetPitch;
    private static long returnStartNanos;
    private static long returnDurationNanos;

    private ApexFreelook() {
        throw new UnsupportedOperationException("Utility class");
    }

    /** Registers the Left Alt keybind in the existing Apex keybind category. */
    public static void register(KeyMapping.Category category) {
        key = KeyBindingHelper.registerKeyBinding(new KeyMapping(
                "key.apex.freelook",
                InputConstants.Type.KEYSYM,
                GLFW.GLFW_KEY_LEFT_ALT,
                category
        ));
    }

    /**
     * Called once at END_CLIENT_TICK. Perspective changes made outside Apex
     * (including vanilla F5) are respected and terminate the active session.
     */
    public static void tick(Minecraft client) {
        if (client == null) return;
        if (active) beginRenderInterpolation();

        if (client.player == null || client.level == null) {
            stop(client, true, false);
            toggleLatch = false;
            suppressHoldUntilRelease = false;
            return;
        }

        if (active) {
            if (!isValidSession(client)) {
                stop(client, true, true);
            } else if (client.options.getCameraType() != CameraType.THIRD_PERSON_BACK) {
                // Vanilla has already cycled the perspective (normally via F5).
                // Do not overwrite the user's new camera type with our saved one.
                stop(client, false, false);
                suppressHoldUntilRelease = !VisualSettings.freelookToggleMode && key != null && key.isDown();
            }
        }

        if (key == null) {
            updateReturn(client);
            return;
        }

        if (client.screen != null) {
            // Do not let a click queued while a screen was open activate Freelook
            // unexpectedly after the screen closes.
            while (key.consumeClick()) {
                // Drain only Apex's own keybind queue.
            }
            updateReturn(client);
            return;
        }

        if (!VisualSettings.freelookEnabled) {
            toggleLatch = false;
            if (active) stop(client, true, true);
            updateReturn(client);
            return;
        }

        boolean requested;
        if (VisualSettings.freelookToggleMode) {
            while (key.consumeClick()) toggleLatch = !toggleLatch;
            requested = toggleLatch;
        } else {
            boolean down = key.isDown();
            if (suppressHoldUntilRelease) {
                if (!down) suppressHoldUntilRelease = false;
                requested = false;
            } else {
                requested = down;
            }
        }

        if (requested && !active) {
            begin(client);
        } else if (!requested && active) {
            stop(client, true, true);
        }

        updateReturn(client);
    }

    private static boolean isValidSession(Minecraft client) {
        return client.player != null
                && client.level != null
                && client.player == owner
                && client.player.level() == ownerLevel
                && client.player.isAlive()
                && !client.player.isRemoved()
                && !client.player.isSpectator()
                && client.getCameraEntity() == client.player;
    }

    private static void begin(Minecraft client) {
        if (client.player == null || client.level == null || key == null) return;
        Entity player = client.player;
        if (!player.isAlive() || player.isRemoved() || player.isSpectator()
                || client.getCameraEntity() != player) return;

        owner = player;
        ownerLevel = client.level;
        returnOwner = null;
        returnLevel = null;
        originalCameraType = client.options.getCameraType();

        cameraYaw = player.getYRot();
        cameraPitch = clamp(player.getXRot(), -90.0f, 90.0f);
        previousCameraYaw = cameraYaw;
        previousCameraPitch = cameraPitch;

        toggleLatch = VisualSettings.freelookToggleMode;
        returning = false;
        active = true;
        client.options.setCameraType(CameraType.THIRD_PERSON_BACK);
    }

    /**
     * Intercepts only the local mouse-look call. Returning true means the
     * vanilla player.turn call must be skipped.
     */
    public static boolean redirectMouseTurn(Entity player, double deltaYaw, double deltaPitch) {
        Minecraft client = Minecraft.getInstance();
        if (!active || client == null || client.screen != null
                || player == null || player != owner || player != client.player
                || client.getCameraEntity() != player) {
            return false;
        }

        float sensitivity = clamp(VisualSettings.freelookSensitivity, 0.25f, 2.0f);
        cameraYaw = wrapDegrees(cameraYaw + (float) deltaYaw * sensitivity);
        float invert = VisualSettings.freelookInvertY ? -1.0f : 1.0f;
        cameraPitch = clamp(cameraPitch + (float) deltaPitch * sensitivity * invert,
                -90.0f, 90.0f);
        return true;
    }

    /** Camera.setup redirect: supplies interpolated camera yaw before third-person back-off. */
    public static float cameraYaw(Entity entity, float partialTick) {
        if (!shouldOverrideCamera(entity)) return entity.getViewYRot(partialTick);
        if (active) return lerpAngle(previousCameraYaw, cameraYaw, partialTick);
        updateReturn(Minecraft.getInstance());
        return returning ? returnYawValue() : entity.getViewYRot(partialTick);
    }

    /** Camera.setup redirect: supplies interpolated camera pitch before third-person back-off. */
    public static float cameraPitch(Entity entity, float partialTick) {
        if (!shouldOverrideCamera(entity)) return entity.getViewXRot(partialTick);
        if (active) return clamp(lerp(previousCameraPitch, cameraPitch, partialTick), -90.0f, 90.0f);
        updateReturn(Minecraft.getInstance());
        return returning ? clamp(returnPitchValue(), -90.0f, 90.0f) : entity.getViewXRot(partialTick);
    }

    private static boolean shouldOverrideCamera(Entity entity) {
        if (entity == null || (!active && !returning)) return false;
        Minecraft client = Minecraft.getInstance();
        return client.player != null
                && entity == client.player
                && client.getCameraEntity() == entity
                && (active
                    ? entity == owner && client.level == ownerLevel
                    : entity == returnOwner && client.level == returnLevel);
    }

    private static void stop(Minecraft client, boolean restorePerspective, boolean allowReturn) {
        if (!active && !returning) return;

        active = false;
        toggleLatch = false;

        if (restorePerspective && client != null && client.options != null
                && client.options.getCameraType() == CameraType.THIRD_PERSON_BACK) {
            CameraType target = VisualSettings.freelookStayThirdPerson
                    ? CameraType.THIRD_PERSON_BACK
                    : originalCameraType;
            if (target != null) client.options.setCameraType(target);
        }

        returning = false;
        pendingCameraType = null;
        int smoothing = Math.max(0, Math.min(2, VisualSettings.freelookReturnSmoothing));
        boolean canEaseBack = allowReturn && smoothing > 0
                && owner != null && client != null && client.player == owner
                && client.level != null && owner.isAlive() && !owner.isSpectator()
                && client.getCameraEntity() == owner;
        if (canEaseBack) {
            returnOwner = owner;
            returnLevel = client.level;
            returnStartYaw = cameraYaw;
            returnStartPitch = cameraPitch;
            returnTargetYaw = owner.getYRot();
            returnTargetPitch = owner.getXRot();
            returnStartNanos = System.nanoTime();
            returnDurationNanos = smoothing == 1 ? FAST_RETURN_NANOS : SMOOTH_RETURN_NANOS;
            returning = true;
        } else {
            returnOwner = null;
            returnLevel = null;
        }

        if (restorePerspective && client != null && client.options != null
                && client.options.getCameraType() == CameraType.THIRD_PERSON_BACK) {
            CameraType target = VisualSettings.freelookStayThirdPerson
                    ? CameraType.THIRD_PERSON_BACK
                    : originalCameraType;
            if (target != null) {
                if (returning) pendingCameraType = target;
                else client.options.setCameraType(target);
            }
        }

        owner = null;
        ownerLevel = null;
        originalCameraType = null;
    }

    private static void updateReturn(Minecraft client) {
        if (!returning) return;
        if (client == null || client.player == null || client.level == null
                || client.player != returnOwner || client.level != returnLevel
                || client.getCameraEntity() != client.player) {
            finishReturn(client);
            return;
        }

        // Refresh the target so ordinary player movement/rotation remains authoritative.
        returnTargetYaw = client.player.getYRot();
        returnTargetPitch = client.player.getXRot();
        if (System.nanoTime() - returnStartNanos >= returnDurationNanos) {
            finishReturn(client);
        }
    }

    private static void finishReturn(Minecraft client) {
        returning = false;
        returnOwner = null;
        returnLevel = null;
        if (client != null && client.options != null && pendingCameraType != null
                && client.options.getCameraType() == CameraType.THIRD_PERSON_BACK) {
            client.options.setCameraType(pendingCameraType);
        }
        pendingCameraType = null;
    }

    private static float returnProgress() {
        if (returnDurationNanos <= 0L) return 1.0f;
        double t = Math.max(0.0, Math.min(1.0,
                (System.nanoTime() - returnStartNanos) / (double) returnDurationNanos));
        // Normalized exponential ease-out that reaches exactly 1.0 at the duration.
        double denominator = 1.0 - Math.exp(-6.0);
        return (float) ((1.0 - Math.exp(-6.0 * t)) / denominator);
    }

    private static float returnYawValue() {
        float t = returnProgress();
        return lerpAngle(returnStartYaw, returnTargetYaw, t);
    }

    private static float returnPitchValue() {
        return lerp(returnStartPitch, returnTargetPitch, returnProgress());
    }

    /** Called once per tick before camera interpolation so mouse changes are smooth at any FPS. */
    public static void beginRenderInterpolation() {
        if (!active) return;
        previousCameraYaw = cameraYaw;
        previousCameraPitch = cameraPitch;
    }

    public static boolean isActive() {
        return active;
    }

    public static String keyLabel() {
        return key == null ? "LEFT ALT" : key.getTranslatedKeyMessage().getString();
    }

    public static void setKeyCode(int keyCode) {
        if (key == null || keyCode < 0) return;
        key.setKey(InputConstants.Type.KEYSYM.getOrCreate(keyCode));
        KeyMapping.resetMapping();
    }

    private static float lerp(float from, float to, float amount) {
        float t = clamp(amount, 0.0f, 1.0f);
        return from + (to - from) * t;
    }

    private static float lerpAngle(float from, float to, float amount) {
        return wrapDegrees(from + wrapDegrees(to - from) * clamp(amount, 0.0f, 1.0f));
    }

    private static float wrapDegrees(float value) {
        float wrapped = value % 360.0f;
        if (wrapped >= 180.0f) wrapped -= 360.0f;
        if (wrapped < -180.0f) wrapped += 360.0f;
        return wrapped;
    }

    private static float clamp(float value, float min, float max) {
        return Math.max(min, Math.min(max, value));
    }
}
