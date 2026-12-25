package com.apex.client.mixin;

import com.apex.client.ApexChatSearch;
import com.apex.client.VisualSettings;
import net.minecraft.client.GuiMessageTag;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MessageSignature;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ChatComponent.class)
public abstract class ChatComponentMixin {
    private static final int APEX_CHAT_HISTORY_SIZE = 500;

    @ModifyConstant(
            method = "addMessageToQueue",
            constant = @Constant(intValue = 100)
    )
    private int apex$extendDisplayedChatHistory(int original) {
        return VisualSettings.chatHistoryEnabled ? APEX_CHAT_HISTORY_SIZE : original;
    }

    @ModifyConstant(
            method = "addRecentChat",
            constant = @Constant(intValue = 100)
    )
    private int apex$extendSentChatHistory(int original) {
        return VisualSettings.chatHistoryEnabled ? APEX_CHAT_HISTORY_SIZE : original;
    }

    @Inject(
            method = "addMessage(Lnet/minecraft/network/chat/Component;Lnet/minecraft/network/chat/MessageSignature;Lnet/minecraft/client/GuiMessageTag;)V",
            at = @At("HEAD")
    )
    private void apex$indexChatMessage(Component message, MessageSignature signature,
                                       GuiMessageTag tag, CallbackInfo ci) {
        ApexChatSearch.record(message);
    }
}
