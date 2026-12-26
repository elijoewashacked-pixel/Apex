package com.apex.client;

import com.apex.client.config.ClientConfig;
import com.apex.client.rehearse.ApexRehearse;
import com.apex.client.gui.ApexClientScreen;
import com.apex.client.gui.ApexHudEditorScreen;
import com.apex.client.optimization.AdaptiveOptimizer;
import com.apex.client.network.ApexCrystalNetwork;
import com.apex.client.optimization.PerformanceMonitor;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import org.lwjgl.glfw.GLFW;

public final class ApexClient implements ClientModInitializer {
    private static KeyMapping openHudCanvas;
    private static KeyMapping captureAndCopyScreenshot;
    private static KeyMapping toggleFlashbackRecording;
    private static KeyMapping pauseFlashbackRecording;

    @Override
    public void onInitializeClient() {
        KeyMapping.Category category = KeyMapping.Category.register(
                Identifier.fromNamespaceAndPath("apex", "client"));
        openHudCanvas = KeyBindingHelper.registerKeyBinding(new KeyMapping(
                "key.apex.open_hud_canvas",
                com.mojang.blaze3d.platform.InputConstants.Type.KEYSYM,
                GLFW.GLFW_KEY_RIGHT_SHIFT,
                category
        ));
        captureAndCopyScreenshot = KeyBindingHelper.registerKeyBinding(new KeyMapping(
                "key.apex.capture_copy",
                com.mojang.blaze3d.platform.InputConstants.Type.KEYSYM,
                GLFW.GLFW_KEY_F6,
                category
        ));
        toggleFlashbackRecording = KeyBindingHelper.registerKeyBinding(new KeyMapping(
                "key.apex.flashback_toggle",
                com.mojang.blaze3d.platform.InputConstants.Type.KEYSYM,
                GLFW.GLFW_KEY_F10,
                category
        ));
        pauseFlashbackRecording = KeyBindingHelper.registerKeyBinding(new KeyMapping(
                "key.apex.flashback_pause",
                com.mojang.blaze3d.platform.InputConstants.Type.KEYSYM,
                GLFW.GLFW_KEY_F8,
                category
        ));

        ClientConfig.load();
        ApexCrystalNetwork.register();
        ApexFreecam.register(category);
        ApexSnapLook.register(category);
        ApexFreeLook.register(category);
        ApexZoom.register(category);
        ApexFullbright.register(category);
        ApexHud.register();
        ApexArmorHud.register();
        CustomHudRegistry.register();
        ApexCrosshair.register();
        ApexMotionBlur.enforceRendererCompatibility();
        ClientTickEvents.START_CLIENT_TICK.register(ApexFreecam::tick);
        ClientTickEvents.END_CLIENT_TICK.register(ApexClient::onClientTick);
    }

    private static void onClientTick(Minecraft client) {
        ApexSnapLook.tick(client);
        ApexFreeLook.tick(client);
        ApexZoom.tick(client);
        ApexCinematicCamera.tick(client);
        ApexFullbright.tick(client);
        PerformanceMonitor.tick(client);
        AdaptiveOptimizer.tick(client);
        while (captureAndCopyScreenshot.consumeClick()) {
            ApexCaptureTools.captureAndOfferCopy(client);
        }
        while (toggleFlashbackRecording.consumeClick()) {
            ApexRehearse.toggleRecording();
        }
        while (pauseFlashbackRecording.consumeClick()) {
            ApexRehearse.togglePause();
        }
        while (openHudCanvas.consumeClick()) {
            if (client.screen instanceof ApexHudEditorScreen editor) {
                editor.onClose();
            } else if (client.screen instanceof ApexClientScreen menu
                    && menu.returnScreen() instanceof ApexHudEditorScreen canvas) {
                // From the feature GUI, Right Shift returns to the canvas instead of
                // creating a second editor layer.
                client.setScreen(canvas);
            } else {
                // Right Shift opens the live, editable HUD canvas first.
                client.setScreen(new ApexHudEditorScreen(client.screen));
            }
        }
    }
}