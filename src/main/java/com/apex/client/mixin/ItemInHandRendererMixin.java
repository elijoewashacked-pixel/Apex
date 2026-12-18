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