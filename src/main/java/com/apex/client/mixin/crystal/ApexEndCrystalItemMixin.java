package com.apex.client.mixin.crystal;

import com.apex.client.ApexCrystalOptimizer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.EndCrystalItem;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

import java.util.List;

@Mixin(EndCrystalItem.class)
public abstract class ApexEndCrystalItemMixin {
    @ModifyVariable(method = "useOn", at = @At("STORE"), ordinal = 0)
    private List<Entity> apex$skipLocallyBrokenCrystals(List<Entity> obstructing) {
        return ApexCrystalOptimizer.isActive()
                ? ApexCrystalOptimizer.keptCrystals().withoutHidden(obstructing)
                : obstructing;
    }
}
