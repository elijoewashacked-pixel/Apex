package com.apex.client.mixin;

import com.apex.client.ApexChatSearch;
import com.apex.client.VisualSettings;
import net.minecraft.client.KeyboardHandler;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.input.CharacterEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(KeyboardHandler.class)
public abstract class KeyboardHandlerChatSearchMixin {
    @Inject(
            method = "charTyped(JLnet/minecraft/client/input/CharacterEvent;)V",
            at = @At("HEAD"),
            cancellable = true
    )
    private void apex$captureSearchText(long windowPointer, CharacterEvent event, CallbackInfo ci) {
        if (VisualSettings.chatSearchEnabled
                && Minecraft.getInstance().screen instanceof ChatScreen
                && ApexChatSearch.isFocused()
                && ApexChatSearch.handleCharacter(event)) {
            ci.cancel();
        }
    }
}
