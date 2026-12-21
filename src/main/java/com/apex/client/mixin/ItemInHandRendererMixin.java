package com.apex.client.mixin;

import com.apex.client.VisualSettings;
import com.apex.client.ApexFreecam;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ItemInHandRenderer.class)
public abstract class ItemInHandRendererMixin {
    @Inject(method = "renderHandsWithItems", at = @At("HEAD"), cancellable = true)
    private void apex$hideHandsInFreecam(CallbackInfo ci) {
        if (ApexFreecam.isActive()) ci.cancel();
    }

    @Inject(method = "applyItemArmTransform", at = @At("TAIL"))
    private void apex$applyViewmodel(PoseStack poseStack, HumanoidArm arm,
                                     float equipProgress, CallbackInfo ci) {
        Minecraft client = Minecraft.getInstance();
        if (client.player == null) return;

        boolean mainHand = arm == client.player.getMainArm();
        float x = mainHand ? VisualSettings.viewmodelX : VisualSettings.offhandViewmodelX;
        float y = mainHand ? VisualSettings.viewmodelY : VisualSettings.offhandViewmodelY;
        float z = mainHand ? VisualSettings.viewmodelZ : VisualSettings.offhandViewmodelZ;
        float rotationX = mainHand ? VisualSettings.viewmodelRotationX : VisualSettings.offhandViewmodelRotationX;
        float rotationY = mainHand ? VisualSettings.viewmodelRotationY : VisualSettings.offhandViewmodelRotationY;
        float rotationZ = mainHand ? VisualSettings.viewmodelRotationZ : VisualSettings.offhandViewmodelRotationZ;
        float scale = mainHand ? VisualSettings.viewmodelScale : VisualSettings.offhandViewmodelScale;

        poseStack.translate(x, y, z);
        poseStack.mulPose(Axis.XP.rotationDegrees(rotationX));
        poseStack.mulPose(Axis.YP.rotationDegrees(rotationY));
        poseStack.mulPose(Axis.ZP.rotationDegrees(rotationZ));
        poseStack.scale(scale, scale, scale);
    }

    @Inject(method = "swingArm", at = @At("HEAD"), cancellable = true)
    private void apex$frontBackSwing(float attack, PoseStack poseStack, int invert,
                                     HumanoidArm arm, CallbackInfo ci) {
        if (!VisualSettings.animationsEnabled || VisualSettings.reducedMotion) return;
        ci.cancel();

        float timedProgress = Mth.clamp(attack * VisualSettings.swingSpeed
                / Math.max(0.01f, VisualSettings.swingDuration), 0.0f, 1.0f);
        // 1.0 smoothness selects the original square-root easing curve.
        float exponent = Mth.lerp(VisualSettings.swingSmoothness, 1.0f, 0.5f);
        float easedProgress = Mth.clamp((float) Math.pow(timedProgress, exponent)
                * VisualSettings.swingTransitionSpeed, 0.0f, 1.0f);
        float eased = Mth.sin(easedProgress * (float) Math.PI);
        float amount = VisualSettings.swingIntensity;
        float depth = eased * VisualSettings.swingDepth * amount;
        float pitch = eased * VisualSettings.swingPitch * amount;

        // Keep the original front/back motion as the default, while exposing independent timing and movement.
        poseStack.translate(0.0f, 0.0f, -depth);
        poseStack.mulPose(Axis.XP.rotationDegrees(-pitch));
    }
}