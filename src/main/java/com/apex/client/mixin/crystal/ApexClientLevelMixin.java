package com.apex.client.mixin.crystal;

import com.apex.client.ApexCrystalOptimizer;
import com.apex.client.VisualSettings;
import com.apex.client.crystal.SequencedLevel;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.prediction.BlockStatePredictionHandler;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ClientLevel.class)
public abstract class ApexClientLevelMixin implements SequencedLevel {
    @Shadow @Final
    private BlockStatePredictionHandler blockStatePredictionHandler;

    @Override
    public int apex$blockSequence() {
        return blockStatePredictionHandler.currentSequence();
    }

    @Inject(method = "entitiesForRendering", at = @At("RETURN"), cancellable = true)
    private void apex$hideKeptCrystals(CallbackInfoReturnable<Iterable<Entity>> cir) {
        if (!ApexCrystalOptimizer.isActive() || VisualSettings.crystalOptimizerKeepRender) return;
        cir.setReturnValue(ApexCrystalOptimizer.keptCrystals().hide(cir.getReturnValue()));
    }

    @Inject(method = "handleBlockChangedAck", at = @At("HEAD"))
    private void apex$releaseKeptCrystals(int sequence, CallbackInfo ci) {
        ApexCrystalOptimizer.keptCrystals().acknowledged(sequence);
    }
}
