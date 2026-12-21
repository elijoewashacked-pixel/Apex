package com.apex.client.mixin.crystal;

import com.apex.client.ApexCrystalOptimizer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

import java.util.function.Predicate;

@Mixin(Level.class)
public abstract class ApexLevelMixin {
    @SuppressWarnings({"ModifyVariableMayUseName", "NameDoesntMatchTargetClass"})
    @ModifyVariable(
            method = "getEntities(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/phys/AABB;Ljava/util/function/Predicate;)Ljava/util/List;",
            at = @At("HEAD"),
            argsOnly = true)
    private Predicate<? super Entity> apex$hideKeptCrystals(Predicate<? super Entity> predicate) {
        if (!((Level) (Object) this).isClientSide() || !ApexCrystalOptimizer.isActive()) {
            return predicate;
        }
        return ApexCrystalOptimizer.keptCrystals().hide(predicate);
    }
}
