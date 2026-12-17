package com.apex.client.mixin;
import com.apex.client.visual.VisualSettings;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
/** Changes only local first-person swing animation duration; attack behavior remains vanilla. */
@Mixin(LivingEntity.class)
public abstract class LivingEntityMixin {
 @Inject(method="getCurrentSwingDuration()I",at=@At("RETURN"),cancellable=true)
 private void apex$adjustCosmeticSwingDuration(CallbackInfoReturnable<Integer> cir){
  if((Object)this!=Minecraft.getInstance().player)return;
  float speed=Math.max(.25f,Math.min(3f,VisualSettings.swingSpeed));
  int adjusted=Math.round(Math.max(1,cir.getReturnValueI())*(VisualSettings.slowSwing?1.65f:1f)/speed);
  cir.setReturnValue(Math.max(1,Math.min(48,adjusted)));
 }
}
