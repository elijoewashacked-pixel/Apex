package com.apex.client.mixin;

import com.apex.client.module.ModuleRegistry;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Applies the separately configured main/offhand transforms to first-person rendering. */
@Mixin(ItemInHandRenderer.class)
public abstract class ItemInHandRendererMixin {
    @Inject(
            method = "renderItem(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/ItemDisplayContext;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;I)V",
            at = @At("HEAD")
    )
    private void apex$pushItemViewmodel(LivingEntity entity, ItemStack stack, ItemDisplayContext context,
                                        PoseStack poseStack, SubmitNodeCollector collector,
                                        int packedLight, CallbackInfo ci) {
        poseStack.pushPose();
        if (!(entity instanceof Player player) || player != Minecraft.getInstance().player) return;
        if (context != ItemDisplayContext.FIRST_PERSON_LEFT_HAND
                && context != ItemDisplayContext.FIRST_PERSON_RIGHT_HAND) return;

        boolean rightSide = context == ItemDisplayContext.FIRST_PERSON_RIGHT_HAND;
        boolean mainHand = rightSide == (player.getMainArm() == HumanoidArm.RIGHT);
        apex$apply(poseStack, mainHand);
    }

    @Inject(
            method = "renderItem(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/ItemDisplayContext;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;I)V",
            at = @At("RETURN")
    )
    private void apex$popItemViewmodel(LivingEntity entity, ItemStack stack, ItemDisplayContext context,
                                       PoseStack poseStack, SubmitNodeCollector collector,
                                       int packedLight, CallbackInfo ci) {
        poseStack.popPose();
    }

    @Inject(
            method = "renderPlayerArm(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;IFFLnet/minecraft/world/entity/HumanoidArm;)V",
            at = @At("HEAD")
    )
    private void apex$pushEmptyHandViewmodel(PoseStack poseStack, SubmitNodeCollector collector,
                                             int packedLight, float equipProgress, float swingProgress,
                                             HumanoidArm arm, CallbackInfo ci) {
        poseStack.pushPose();
        Player player = Minecraft.getInstance().player;
        if (player != null && Minecraft.getInstance().level != null) {
            apex$apply(poseStack, arm == player.getMainArm());
        }
    }

    @Inject(
            method = "renderPlayerArm(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;IFFLnet/minecraft/world/entity/HumanoidArm;)V",
            at = @At("RETURN")
    )
    private void apex$popEmptyHandViewmodel(PoseStack poseStack, SubmitNodeCollector collector,
                                            int packedLight, float equipProgress, float swingProgress,
                                             HumanoidArm arm, CallbackInfo ci) {
        poseStack.popPose();
    }

    /**
     * Speeds up or slows down the visual swing curve only. It does not modify
     * player attack cooldowns, attack packets, or server-side combat timing.
     */
    @ModifyVariable(
            method = "renderArmWithItem(Lnet/minecraft/client/player/AbstractClientPlayer;FFLnet/minecraft/world/InteractionHand;FLnet/minecraft/world/item/ItemStack;FLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;I)V",
            at = @At("HEAD"),
            argsOnly = true,
            ordinal = 2
    )
    private float apex$adjustVisualSwingSpeed(float vanillaSwingProgress) {
        float progress = Math.max(0.0f, Math.min(1.0f, vanillaSwingProgress));
        float speed = Math.max(0.25f, Math.min(3.0f, ModuleRegistry.viewmodelSwingSpeed));
        return (float) (1.0 - Math.pow(1.0 - progress, speed));
    }

    @Unique
    private static void apex$apply(PoseStack poseStack, boolean mainHand) {
        float x = mainHand ? ModuleRegistry.viewmodelMainX : ModuleRegistry.viewmodelOffX;
        float y = mainHand ? ModuleRegistry.viewmodelMainY : ModuleRegistry.viewmodelOffY;
        float z = mainHand ? ModuleRegistry.viewmodelMainZ : ModuleRegistry.viewmodelOffZ;
        float pitch = mainHand ? ModuleRegistry.viewmodelMainPitch : ModuleRegistry.viewmodelOffPitch;
        float yaw = mainHand ? ModuleRegistry.viewmodelMainYaw : ModuleRegistry.viewmodelOffYaw;
        float roll = mainHand ? ModuleRegistry.viewmodelMainRoll : ModuleRegistry.viewmodelOffRoll;
        float scale = mainHand ? ModuleRegistry.viewmodelMainScale : ModuleRegistry.viewmodelOffScale;

        poseStack.translate(x, y, z);
        poseStack.mulPose(Axis.XP.rotationDegrees(pitch));
        poseStack.mulPose(Axis.YP.rotationDegrees(yaw));
        poseStack.mulPose(Axis.ZP.rotationDegrees(roll));
        poseStack.scale(scale, scale, scale);
    }
}
