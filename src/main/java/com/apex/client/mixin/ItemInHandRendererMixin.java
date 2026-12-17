package com.apex.client.mixin;

import com.apex.client.VisualSettings;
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
    @Inject(method = "applyItemArmTransform", at = @At("TAIL"))
    private void apex$applyViewmodel(PoseStack poseStack, HumanoidArm arm,
                                     float equipProgress, CallbackInfo ci) {
        Minecraft client = Minecraft.getInstance();
        if (client.player == null || arm != client.player.getMainArm()) return;

        poseStack.translate(VisualSettings.viewmodelX, VisualSettings.viewmodelY, VisualSettings.viewmodelZ);
        poseStack.mulPose(Axis.XP.rotationDegrees(VisualSettings.viewmodelRotationX));
        poseStack.mulPose(Axis.YP.rotationDegrees(VisualSettings.viewmodelRotationY));
        poseStack.mulPose(Axis.ZP.rotationDegrees(VisualSettings.viewmodelRotationZ));
        float scale = VisualSettings.viewmodelScale;
        poseStack.scale(scale, scale, scale);
    }

    @Inject(method = "swingArm", at = @At("HEAD"), cancellable = true)
    private void apex$frontBackSwing(float attack, PoseStack poseStack, int invert,
                                     HumanoidArm arm, CallbackInfo ci) {
        ci.cancel();
        if (!VisualSettings.animationsEnabled || VisualSettings.reducedMotion) return;

        float progress = Mth.clamp(attack, 0.0f, 1.0f);
        float eased = Mth.sin(Mth.sqrt(progress) * (float) Math.PI);
        float amount = VisualSettings.swingIntensity;
        float depth = eased * 0.115f * amount;
        float pitch = eased * 7.5f * amount;

        // Replace vanilla's broad lateral arc with a compact forward/back sweep.
        poseStack.translate(0.0f, 0.0f, -depth);
        poseStack.mulPose(Axis.XP.rotationDegrees(-pitch));
    }
}