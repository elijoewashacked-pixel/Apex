package com.apex.client.mixin;

import com.apex.client.HitColorEffect;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LivingEntityRenderer.class)
public abstract class LivingEntityRendererMixin {
    @Inject(method = "extractRenderState", at = @At("TAIL"))
    private void apex$bindHitColorState(LivingEntity entity, LivingEntityRenderState state,
                                        float tickDelta, CallbackInfo ci) {
        HitColorEffect.bindEntity(state, entity.getId());
    }

    @Inject(method = "getModelTint", at = @At("RETURN"), cancellable = true)
    private void apex$applyHitColor(LivingEntityRenderState state,
                                   CallbackInfoReturnable<Integer> cir) {
        int original = cir.getReturnValue();
        int tinted = HitColorEffect.apply(state, original);
        if (tinted != original) cir.setReturnValue(tinted);
    }
}
