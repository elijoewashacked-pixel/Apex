package com.apex.client.mixin;

import com.apex.client.ApexChatSearch;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ChatScreen.class)
public abstract class ChatScreenMixin {
    @Inject(method = "render", at = @At("TAIL"))
    private void apex$renderChatSearch(GuiGraphics graphics, int mouseX, int mouseY,
                                       float partialTick, CallbackInfo ci) {
        ApexChatSearch.draw(graphics, Minecraft.getInstance().getWindow().getGuiScaledWidth());
    }

    @Inject(method = "mouseClicked", at = @At("HEAD"), cancellable = true)
    private void apex$focusChatSearch(MouseButtonEvent event, boolean doubleClick,
                                      CallbackInfoReturnable<Boolean> cir) {
        if (event.button() != 0) return;
        int screenWidth = Minecraft.getInstance().getWindow().getGuiScaledWidth();
        if (ApexChatSearch.handleMouseClick(event.x(), event.y(), screenWidth)) {
            cir.setReturnValue(true);
        }
    }

    @Inject(method = "keyPressed", at = @At("HEAD"), cancellable = true)
    private void apex$handleSearchKeys(KeyEvent event,
                                       CallbackInfoReturnable<Boolean> cir) {
        if (ApexChatSearch.handleKey(event.key(), event.modifiers())) {
            cir.setReturnValue(true);
        }
    }

    @Inject(method = "removed", at = @At("TAIL"))
    private void apex$closeSearch(CallbackInfo ci) {
        ApexChatSearch.onChatClosed();
    }
}
