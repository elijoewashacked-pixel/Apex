package com.apex.client.mixin.crystal;

import com.apex.client.ApexCrystalOptimizer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.boss.enderdragon.EndCrystal;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MultiPlayerGameMode.class)
public abstract class ApexMultiPlayerGameModeMixin {
    @Inject(
            method = "attack",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/world/entity/player/Player;attack(Lnet/minecraft/world/entity/Entity;)V",
                    shift = At.Shift.AFTER))
    private void apex$optimisticallyHideBrokenCrystal(Player player, Entity entity, CallbackInfo ci) {
        if (!(entity instanceof EndCrystal crystal) || !ApexCrystalOptimizer.isActive()) return;
        ApexCrystalOptimizer.crystalBreaker().breakIfPossible(Minecraft.getInstance(), crystal);
    }
}
