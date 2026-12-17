package com.apex.client.mixin;
import com.apex.client.visual.VisualSettings;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
/** Cosmetic hand placement with a smooth forward/back swing translation. */
@Mixin(ItemInHandRenderer.class)
public abstract class ItemInHandRendererMixin {
 @Inject(method="renderItem(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/ItemDisplayContext;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;I)V",at=@At("HEAD"))
 private void apex$pushViewmodel(LivingEntity e,ItemStack s,ItemDisplayContext c,PoseStack p,SubmitNodeCollector out,int light,CallbackInfo ci){
  p.pushPose();if(!(e instanceof Player player)||player!=Minecraft.getInstance().player)return;
  if(c!=ItemDisplayContext.FIRST_PERSON_LEFT_HAND&&c!=ItemDisplayContext.FIRST_PERSON_RIGHT_HAND)return;
  boolean right=c==ItemDisplayContext.FIRST_PERSON_RIGHT_HAND,main=right==(player.getMainArm()==HumanoidArm.RIGHT);apex$apply(p,player,main);
 }
 @Inject(method="renderItem(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/ItemDisplayContext;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;I)V",at=@At("RETURN"))
 private void apex$popViewmodel(LivingEntity e,ItemStack s,ItemDisplayContext c,PoseStack p,SubmitNodeCollector out,int light,CallbackInfo ci){p.popPose();}
 @Inject(method="renderPlayerArm(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;IFFLnet/minecraft/world/entity/HumanoidArm;)V",at=@At("HEAD"))
 private void apex$pushEmptyHand(PoseStack p,SubmitNodeCollector out,int light,float equip,float swing,HumanoidArm arm,CallbackInfo ci){p.pushPose();Player player=Minecraft.getInstance().player;if(player!=null&&Minecraft.getInstance().level!=null)apex$apply(p,player,arm==player.getMainArm());}
 @Inject(method="renderPlayerArm(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;IFFLnet/minecraft/world/entity/HumanoidArm;)V",at=@At("RETURN"))
 private void apex$popEmptyHand(PoseStack p,SubmitNodeCollector out,int light,float equip,float swing,HumanoidArm arm,CallbackInfo ci){p.popPose();}
 @Unique private static void apex$apply(PoseStack p,Player player,boolean main){
  float x=main?VisualSettings.viewmodelMainX:VisualSettings.viewmodelOffX,y=main?VisualSettings.viewmodelMainY:VisualSettings.viewmodelOffY,z=main?VisualSettings.viewmodelMainZ:VisualSettings.viewmodelOffZ;
  float pitch=main?VisualSettings.viewmodelMainPitch:VisualSettings.viewmodelOffPitch,yaw=main?VisualSettings.viewmodelMainYaw:VisualSettings.viewmodelOffYaw,roll=main?VisualSettings.viewmodelMainRoll:VisualSettings.viewmodelOffRoll,scale=main?VisualSettings.viewmodelMainScale:VisualSettings.viewmodelOffScale;
  float swing=player.getAttackAnim(1f),travel=Mth.sin(swing*(float)Math.PI)*VisualSettings.swingTravel;
  p.translate(x,y,z-travel);p.mulPose(Axis.XP.rotationDegrees(pitch));p.mulPose(Axis.YP.rotationDegrees(yaw));p.mulPose(Axis.ZP.rotationDegrees(roll));p.scale(scale,scale,scale);
 }
}
