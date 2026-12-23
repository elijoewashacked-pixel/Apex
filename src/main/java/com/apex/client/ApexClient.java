package com.apex.client;

import com.apex.client.config.ClientConfig;
import com.apex.client.gui.ApexClientScreen;
import com.apex.client.mixin.OptionInstanceAccessor;
import com.apex.client.module.Module;
import com.apex.client.module.ModuleRegistry;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import org.lwjgl.glfw.GLFW;

/**
 * Visual-only client entry point. Runtime work is limited to the menu and
 * local display preferences; no player movement, combat, interaction,
 * targeting, packet manipulation, or world-information overlays are executed.
 */
public final class ApexClient implements ClientModInitializer {
    private static KeyMapping openMenu;
    private static double originalGamma = Double.NaN;

    @Override
    public void onInitializeClient() {
        KeyMapping.Category category = KeyMapping.Category.register(
                Identifier.fromNamespaceAndPath("apex", "client"));
        openMenu = KeyBindingHelper.registerKeyBinding(new KeyMapping(
                "key.apex.open_menu",
                com.mojang.blaze3d.platform.InputConstants.Type.KEYSYM,
                GLFW.GLFW_KEY_RIGHT_SHIFT,
                category));
        ClientConfig.load();
        ApexHud.register();
        ClientTickEvents.END_CLIENT_TICK.register(ApexClient::tick);
    }

    private static void tick(Minecraft client) {
        while (openMenu.consumeClick()) client.setScreen(new ApexClientScreen());

        if (client.player == null) {
            restoreGamma(client);
            return;
        }
        if (client.screen instanceof ApexClientScreen) {
            restoreGamma(client);
            return;
        }

        if (isEnabled("Fullbright")) {
            if (Double.isNaN(originalGamma)) originalGamma = client.options.gamma().get();
            setGamma(client, Math.max(1.0, Math.min(15.0, ModuleRegistry.fullbrightGamma)));
        } else {
            restoreGamma(client);
        }
    }

    private static void restoreGamma(Minecraft client) {
        if (!Double.isNaN(originalGamma)) {
            setGamma(client, originalGamma);
            originalGamma = Double.NaN;
        }
    }

    @SuppressWarnings("unchecked")
    private static void setGamma(Minecraft client, double gamma) {
        ((OptionInstanceAccessor<Double>) (Object) client.options.gamma()).apex$setValue(gamma);
    }

    public static boolean isEnabled(String name) {
        Module module = ModuleRegistry.get(name);
        return module != null && module.enabled();
    }
}
