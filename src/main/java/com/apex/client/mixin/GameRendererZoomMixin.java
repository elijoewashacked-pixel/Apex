package com.apex.client.mixin;

import com.apex.client.ApexZoom;
import net.minecraft.client.Camera;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Applies frame-interpolated zoom in Minecraft's renderer-independent FOV pipeline. */
@Mixin(GameRenderer.class)
public abstract class GameRendererZoomMixin {
    @Inject(method = "getFov", at = @At("RETURN"), cancellable = true)
    private void apex$applyZoom(Camera camera, float tickProgress, boolean changingFov,
                                CallbackInfoReturnable<Float> callback) {
        if (!ApexZoom.isZoomActive()) return;
        float zoomedFov = callback.getReturnValue() / ApexZoom.factor(tickProgress);
        callback.setReturnValue(Math.max(1.0f, zoomedFov));
    }
}
