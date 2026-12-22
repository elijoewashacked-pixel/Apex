package com.apex.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.Camera;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.ClientInput;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/** Independent free-flight camera; H toggles it and J switches movement back to the player. */
public final class ApexFreecam {
    private static KeyMapping toggleKey;
    private static KeyMapping movementModeKey;
    private static final ClientInput NEUTRAL_INPUT = new ClientInput();

    private static boolean active;
    private static boolean playerMovement;
    private static LocalPlayer boundPlayer;
    private static ClientInput savedPlayerInput;
    private static Vec3 previousPosition;
    private static Vec3 cameraPosition;
    private static float cameraYaw;
    private static float cameraPitch;
    private static long lastUpdateNanos;

    private ApexFreecam() {}

    public static void register(KeyMapping.Category category) {
        toggleKey = KeyBindingHelper.registerKeyBinding(new KeyMapping(
                "key.apex.freecam", InputConstants.Type.KEYSYM,
                VisualSettings.freecamKeyCode, category));
        movementModeKey = KeyBindingHelper.registerKeyBinding(new KeyMapping(
                "key.apex.freecam_movement", InputConstants.Type.KEYSYM,
                VisualSettings.freecamMovementKeyCode, category));
    }

    public static boolean setToggleKeyCode(int keyCode) {
        if (toggleKey == null || keyCode < 0 || keyCode == VisualSettings.snaplookKeyCode
                || keyCode == VisualSettings.freelookKeyCode
                || keyCode == VisualSettings.freelookToggleKeyCode
                || keyCode == VisualSettings.freecamMovementKeyCode) return false;
        VisualSettings.freecamKeyCode = keyCode;
        toggleKey.setKey(InputConstants.Type.KEYSYM.getOrCreate(keyCode));
        KeyMapping.resetMapping();
        stop(Minecraft.getInstance());
        return true;
    }

    public static boolean setMovementKeyCode(int keyCode) {
        if (movementModeKey == null || keyCode < 0 || keyCode == VisualSettings.snaplookKeyCode
                || keyCode == VisualSettings.freelookKeyCode
                || keyCode == VisualSettings.freelookToggleKeyCode
                || keyCode == VisualSettings.freecamKeyCode) return false;
        VisualSettings.freecamMovementKeyCode = keyCode;
        movementModeKey.setKey(InputConstants.Type.KEYSYM.getOrCreate(keyCode));
        KeyMapping.resetMapping();
        stop(Minecraft.getInstance());
        return true;
    }

    public static String keyLabel() {
        return toggleKey == null ? "H" : toggleKey.getTranslatedKeyMessage().getString();
    }

    public static String movementKeyLabel() {
        return movementModeKey == null ? "J" : movementModeKey.getTranslatedKeyMessage().getString();
    }

    public static void tick(Minecraft client) {
        boolean canUse = client != null && VisualSettings.freecamEnabled
                && client.player != null && client.level != null
                && client.screen == null && client.isWindowActive()
                && !ApexCinematicCamera.isPlaybackActive();
        if (!canUse) {
            if (active) stop(client);
            drainKeyClicks();
            return;
        }

        while (toggleKey != null && toggleKey.consumeClick()) {
            if (active) stop(client);
            else start(client);
        }
        if (!active) return;
        if (client.player != boundPlayer) {
            stop(client);
            return;
        }

        while (movementModeKey != null && movementModeKey.consumeClick()) {
            playerMovement = !playerMovement;
            applyPlayerInput();
            previousPosition = cameraPosition;
            lastUpdateNanos = System.nanoTime();
        }
        if (!playerMovement) updateCameraMovement(client);
    }

    private static void drainKeyClicks() {
        while (toggleKey != null && toggleKey.consumeClick()) { }
        while (movementModeKey != null && movementModeKey.consumeClick()) { }
    }

    private static void start(Minecraft client) {
        if (client == null || client.player == null || ApexCinematicCamera.isPlaybackActive()) return;
        ApexSnapLook.stop(client);
        ApexFreeLook.stop();

        boundPlayer = client.player;
        savedPlayerInput = boundPlayer.input;
        Camera camera = client.gameRenderer.getMainCamera();
        cameraPosition = camera.position();
        previousPosition = cameraPosition;
        cameraYaw = camera.yRot();
        cameraPitch = camera.xRot();

        playerMovement = false;
        active = true;
        lastUpdateNanos = System.nanoTime();
        applyPlayerInput();
    }

    private static void updateCameraMovement(Minecraft client) {
        long now = System.nanoTime();
        double deltaSeconds = Math.max(0.0, Math.min(0.10,
                (now - lastUpdateNanos) / 1_000_000_000.0));
        lastUpdateNanos = now;
        previousPosition = cameraPosition;

        double forward = (client.options.keyUp.isDown() ? 1.0 : 0.0)
                - (client.options.keyDown.isDown() ? 1.0 : 0.0);
        // Minecraft's side-key input is applied from the camera's right axis.
        // Reverse the key difference so A/Left moves the camera left and D/Right
        // moves it right relative to the current view direction.
        double strafe = (client.options.keyLeft.isDown() ? 1.0 : 0.0)
                - (client.options.keyRight.isDown() ? 1.0 : 0.0);
        double vertical = (client.options.keyJump.isDown() ? 1.0 : 0.0)
                - (client.options.keyShift.isDown() ? 1.0 : 0.0);
        double magnitude = Math.sqrt(forward * forward + strafe * strafe + vertical * vertical);
        if (magnitude < 1.0E-6) return;
        if (magnitude > 1.0) {
            forward /= magnitude;
            strafe /= magnitude;
            vertical /= magnitude;
        }

        double yaw = Math.toRadians(cameraYaw);
        double dx = strafe * Math.cos(yaw) - forward * Math.sin(yaw);
        double dz = strafe * Math.sin(yaw) + forward * Math.cos(yaw);
        double speed = Math.max(0.5, Math.min(30.0, VisualSettings.freecamSpeed));
        if (client.options.keySprint.isDown()) speed *= 2.5;
        double distance = speed * deltaSeconds;
        cameraPosition = cameraPosition.add(dx * distance, vertical * distance, dz * distance);
    }

    private static void applyPlayerInput() {
        if (boundPlayer == null || savedPlayerInput == null) return;
        boundPlayer.input = playerMovement ? savedPlayerInput : NEUTRAL_INPUT;
    }

    public static void stop(Minecraft client) {
        if (boundPlayer != null && savedPlayerInput != null) boundPlayer.input = savedPlayerInput;
        active = false;
        playerMovement = false;
        boundPlayer = null;
        savedPlayerInput = null;
        previousPosition = null;
        cameraPosition = null;
        lastUpdateNanos = 0L;
    }

    public static void stop() { stop(Minecraft.getInstance()); }

    public static boolean captureTurn(Entity entity, double deltaYaw, double deltaPitch) {
        Minecraft client = Minecraft.getInstance();
        if (!isCameraControl() || client.player != entity || client.screen != null) return false;
        cameraYaw += (float) (deltaYaw * 0.15);
        cameraPitch = Math.max(-90.0f, Math.min(90.0f, cameraPitch + (float) (deltaPitch * 0.15)));
        return true;
    }

    public static boolean isActive() { return active; }
    public static boolean isCameraControl() { return active && !playerMovement; }
    public static boolean isPlayerMovement() { return active && playerMovement; }
    public static float cameraYaw() { return cameraYaw; }
    public static float cameraPitch() { return cameraPitch; }

    public static Vec3 cameraPosition(float partialTick) {
        if (cameraPosition == null) return Vec3.ZERO;
        return previousPosition == null ? cameraPosition
                : previousPosition.lerp(cameraPosition, Math.max(0.0, Math.min(1.0, partialTick)));
    }
}
