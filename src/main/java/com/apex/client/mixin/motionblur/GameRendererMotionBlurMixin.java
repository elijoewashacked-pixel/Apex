package com.apex.client.mixin.motionblur;

import com.apex.client.ApexMotionBlur;
import com.mojang.blaze3d.resource.CrossFrameResourcePool;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GameRenderer.class)
public abstract class GameRendererMotionBlurMixin {
    @Shadow @Final private Minecraft minecraft;
    @Shadow @Final private CrossFrameResourcePool resourcePool;

    @Inject(
            method = "render(Lnet/minecraft/client/DeltaTracker;Z)V",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/renderer/fog/FogRenderer;endFrame()V",
                    shift = At.Shift.BEFORE
            )
    )
    private void apex$applyTemporalMotionBlur(DeltaTracker deltaTracker,
                                               boolean renderWorld,
                                               CallbackInfo ci) {
        ApexMotionBlur.render(minecraft, resourcePool, renderWorld);
    }

    @Inject(method = "close", at = @At("TAIL"))
    private void apex$releaseMotionBlurState(CallbackInfo ci) {
        ApexMotionBlur.onRendererClose();
    }
}