package com.apex.client;

import com.apex.client.config.ClientConfig;
import com.apex.client.gui.ApexClientScreen;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import com.mojang.blaze3d.platform.InputConstants;
import org.lwjgl.glfw.GLFW;

/** Visual-only client bootstrap. No movement, combat, entity, or world manipulation handlers. */
public final class ApexClient implements ClientModInitializer {
    private static KeyMapping openMenu,editHud;
    @Override public void onInitializeClient(){
        KeyMapping.Category category=KeyMapping.Category.register(Identifier.fromNamespaceAndPath("apex","client"));
        openMenu=KeyBindingHelper.registerKeyBinding(new KeyMapping("key.apex.open_menu",InputConstants.Type.KEYSYM,GLFW.GLFW_KEY_RIGHT_SHIFT,category));
        editHud=KeyBindingHelper.registerKeyBinding(new KeyMapping("key.apex.edit_hud",InputConstants.Type.KEYSYM,GLFW.GLFW_KEY_F8,category));
        ClientConfig.load();ApexHud.register();ClientTickEvents.END_CLIENT_TICK.register(ApexClient::tick);
    }
    private static void tick(Minecraft client){
        while(openMenu.consumeClick()){if(client.screen instanceof ApexClientScreen)client.setScreen(null);else{ApexHud.stopEditMode();client.setScreen(new ApexClientScreen());}}
        while(editHud.consumeClick())if(client.screen==null)ApexHud.toggleEditMode(client);
    }
}
