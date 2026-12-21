package com.apex.client.mixin.crystal;

import com.apex.client.crystal.KeptCrystal;
import net.minecraft.world.entity.boss.enderdragon.EndCrystal;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(EndCrystal.class)
public abstract class ApexEndCrystalMixin implements KeptCrystal {
    @Unique private boolean apex$kept;
    @Unique private long apex$keptAt;
    @Unique private int apex$sequence;

    @Override
    public void apex$keep(long keptAt, int sequence) {
        apex$kept = true;
        apex$keptAt = keptAt;
        apex$sequence = sequence;
    }

    @Override
    public void apex$release() {
        apex$kept = false;
    }

    @Override
    public boolean apex$isKept() {
        return apex$kept;
    }

    @Override
    public long apex$keptAt() {
        return apex$keptAt;
    }

    @Override
    public int apex$sequence() {
        return apex$sequence;
    }
}
