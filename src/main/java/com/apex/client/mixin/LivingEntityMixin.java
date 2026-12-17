package com.apex.client.mixin;

import com.apex.client.module.ModuleRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Extends the local player's animation swing duration without changing attack
 * cooldowns, attack packets, or server combat timing.
 */
@Mixin(LivingEntity.class)
public abstract class LivingEntityMixin {
    @Inject(method = "getCurrentSwingDuration()I", at = @At("RETURN"), cancellable = true)
    private void apex$adjustLocalSwingDuration(CallbackInfoReturnable<Integer> cir) {
        if ((Object) this != Minecraft.getInstance().player) return;

        float speed = Math.max(0.25f, Math.min(3.0f, ModuleRegistry.viewmodelSwingSpeed));
        float slowMultiplier = ModuleRegistry.viewmodelSlowSwing ? 2.0f : 1.0f;
        int baseDuration = Math.max(1, cir.getReturnValueI());
        int adjusted = Math.round(baseDuration * slowMultiplier / speed);
        cir.setReturnValue(Math.max(1, Math.min(48, adjusted)));
    }
}
