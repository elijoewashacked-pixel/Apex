package com.apex.client.mixin;

import com.apex.client.ApexCaptureTools;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Screenshot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

import java.util.function.Consumer;

/**
 * Hooks Minecraft's real screenshot-save path. Both vanilla F2 and Apex's F6/menu
 * shortcut pass through Screenshot.grab, so they save normally and share the same
 * captured pixels with the operating-system clipboard.
 */
@Mixin(Screenshot.class)
public abstract class ScreenshotMixin {
    @ModifyArg(
            method = "grab(Ljava/io/File;Ljava/lang/String;Lcom/mojang/blaze3d/pipeline/RenderTarget;ILjava/util/function/Consumer;)V",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/Screenshot;takeScreenshot(Lcom/mojang/blaze3d/pipeline/RenderTarget;ILjava/util/function/Consumer;)V"
            ),
            index = 2
    )
    private static Consumer<NativeImage> apex$copyCapturedScreenshot(
            Consumer<NativeImage> vanillaCallback) {
        return image -> {
            ApexCaptureTools.copyScreenshotToClipboard(image);
            vanillaCallback.accept(image);
        };
    }
}
