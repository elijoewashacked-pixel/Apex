package com.apex.client;

import com.apex.client.config.ClientConfig;
import com.apex.client.gui.ApexClientScreen;
import com.apex.client.gui.ApexSoftShapes;
import com.apex.client.optimization.AdaptiveOptimizer;
import com.apex.client.optimization.PerformanceMonitor;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import org.lwjgl.glfw.GLFW;

public final class ApexClient implements ClientModInitializer {
    private static KeyMapping openMenu;

    @Override
    public void onInitializeClient() {
        KeyMapping.Category category = KeyMapping.Category.register(
                Identifier.fromNamespaceAndPath("apex", "client"));
        openMenu = KeyBindingHelper.registerKeyBinding(new KeyMapping(
                "key.apex.open_menu",
                com.mojang.blaze3d.platform.InputConstants.Type.KEYSYM,
                GLFW.GLFW_KEY_RIGHT_SHIFT,
                category
        ));

        ClientConfig.load();
        ApexFreelook.register(category);
        ApexSoftShapes.initialize();
        ApexHud.register();
        ApexCrosshair.register();
        ApexSelfAura.register();
        ClientTickEvents.END_CLIENT_TICK.register(ApexClient::onClientTick);
    }

    private static void onClientTick(Minecraft client) {
        PerformanceMonitor.tick(client);
        AdaptiveOptimizer.tick(client);
        ApexFreelook.tick(client);
        while (openMenu.consumeClick()) {
            if (client.screen instanceof ApexClientScreen) {
                client.setScreen(null);
            } else {
                client.setScreen(new ApexClientScreen());
            }
        }
    }
}