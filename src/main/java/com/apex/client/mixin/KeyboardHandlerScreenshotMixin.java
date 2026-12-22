package com.apex.client.mixin;

import com.apex.client.ApexCaptureTools;
import com.mojang.blaze3d.pipeline.RenderTarget;
import net.minecraft.client.KeyboardHandler;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import java.io.File;
import java.util.function.Consumer;

/**
 * Routes Minecraft's F2 screenshot through Apex so its save confirmation can include
 * a clickable [Copy] action. Minecraft still performs the actual screenshot capture
 * and PNG write through its native Screenshot.grab method.
 */
@Mixin(KeyboardHandler.class)
public abstract class KeyboardHandlerScreenshotMixin {
    @Redirect(
            method = "keyPress",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/Screenshot;grab(Ljava/io/File;Lcom/mojang/blaze3d/pipeline/RenderTarget;Ljava/util/function/Consumer;)V"
            )
    )
    private void apex$offerScreenshotCopyAction(
            File gameDirectory,
            RenderTarget renderTarget,
            Consumer<Component> vanillaCallback
    ) {
        ApexCaptureTools.captureAndOfferCopy(Minecraft.getInstance(), gameDirectory, renderTarget);
    }
}
