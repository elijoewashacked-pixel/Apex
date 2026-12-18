package com.apex.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.apex.client.config.ClientConfig;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;

/** Persistent client-side fullbright toggle. Does not apply a potion effect or alter server state. */
public final class ApexFullbright {
    private static KeyMapping key;

    private ApexFullbright() {}

    public static void register(KeyMapping.Category category) {
        key = KeyBindingHelper.registerKeyBinding(new KeyMapping(
                "key.apex.fullbright",
                InputConstants.Type.KEYSYM,
                71, // G
                category
        ));
    }

    public static void tick(Minecraft client) {
        if (key == null) return;
        while (key.consumeClick()) {
            // Consume key presses in screens too, but only toggle from normal gameplay.
            if (client.screen == null) {
                VisualSettings.fullbrightEnabled = !VisualSettings.fullbrightEnabled;
                ClientConfig.save();
            }
        }
    }
}
