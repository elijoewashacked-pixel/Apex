package com.apex.client.mixin.crystal;

import com.apex.client.ApexCrystalOptimizer;
import net.minecraft.client.Minecraft;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Minecraft.class)
public abstract class ApexMinecraftMixin {
    @Inject(method = "tick", at = @At("HEAD"))
    private void apex$countClientTick(CallbackInfo ci) {
        ApexCrystalOptimizer.onClientTick((Minecraft) (Object) this);
    }

    @Inject(method = "startAttack", at = @At("HEAD"))
    private void apex$aimPastKeptCrystal(CallbackInfoReturnable<Boolean> cir) {
        if (ApexCrystalOptimizer.isActive()) {
            ApexCrystalOptimizer.pastKeptCrystal().attackStarted((Minecraft) (Object) this);
        }
    }

    @Inject(method = "startAttack", at = @At("RETURN"))
    private void apex$restoreAttackCrosshair(CallbackInfoReturnable<Boolean> cir) {
        ApexCrystalOptimizer.pastKeptCrystal().attackEnded((Minecraft) (Object) this);
    }

    @Inject(method = "startUseItem", at = @At("HEAD"))
    private void apex$placePastKeptCrystal(CallbackInfo ci) {
        if (ApexCrystalOptimizer.isActive()) {
            ApexCrystalOptimizer.pastKeptCrystal().useStarted((Minecraft) (Object) this);
        }
    }

    @ModifyVariable(method = "startUseItem", at = @At("STORE"), ordinal = 0)
    private ItemStack apex$aimForCorrectHand(ItemStack stack) {
        ApexCrystalOptimizer.pastKeptCrystal().handTried((Minecraft) (Object) this, stack);
        return stack;
    }

    @Inject(method = "startUseItem", at = @At("RETURN"))
    private void apex$restoreUseCrosshair(CallbackInfo ci) {
        ApexCrystalOptimizer.pastKeptCrystal().useEnded((Minecraft) (Object) this);
    }
}
