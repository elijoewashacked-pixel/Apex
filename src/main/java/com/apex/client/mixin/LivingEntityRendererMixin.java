package com.apex.client.mixin;

import com.apex.client.ApexAuraStyle;
import com.apex.client.VisualSettings;
import com.apex.client.HitColorEffect;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LivingEntityRenderer.class)
public abstract class LivingEntityRendererMixin {
    @Inject(method = "getModelTint", at = @At("RETURN"), cancellable = true)
    private void apex$makeLocalGlassTranslucent(LivingEntityRenderState state,
                                                CallbackInfoReturnable<Integer> cir) {
        if (!VisualSettings.selfAuraEnabled
                || ApexAuraStyle.fromIndex(VisualSettings.selfAuraStyle) != ApexAuraStyle.GLASS_FORM
                || !(state instanceof AvatarRenderState avatarState)
                || state.isInvisibleToPlayer) {
            return;
        }

        Minecraft client = Minecraft.getInstance();
        if (client.player == null || avatarState.id != client.player.getId()) return;

        // PlayerModel already uses the translucent entity material; this alpha makes
        // the actual skin/clothing beneath the animated glass surface visible.
        cir.setReturnValue(0x1CFFFFFF);
    }

    @Inject(method = "extractRenderState", at = @At("TAIL"))
    private void apex$bindHitColorState(LivingEntity entity, LivingEntityRenderState state,
                                        float tickDelta, org.spongepowered.asm.mixin.injection.callback.CallbackInfo ci) {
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
