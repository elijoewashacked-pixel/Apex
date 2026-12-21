package com.apex.client.crystal;

import com.google.common.collect.Iterables;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.boss.enderdragon.EndCrystal;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import java.util.function.Supplier;

/**
 * Holds a short-lived local tombstone for a crystal after a valid hit.
 * Server acknowledgements release it early; a bounded tick timeout handles rejected hits.
 */
public final class KeptCrystals {
    private static final long HIDDEN_TICKS = 30L;

    private final List<EndCrystal> kept = new ArrayList<>();
    private long lastKeptAt;
    private volatile long ticks;
    private boolean seeingPast;

    private static boolean isHidden(Entity entity, long keptSince) {
        return entity instanceof KeptCrystal crystal
                && crystal.apex$isKept()
                && crystal.apex$keptAt() - keptSince > 0L;
    }

    public boolean isHidden(Entity entity) {
        return isHidden(entity, ticks - HIDDEN_TICKS);
    }

    public void keep(EndCrystal crystal, int sequence) {
        long now = ticks;
        forgetSettled(now - HIDDEN_TICKS);
        // Hitting the same locally hidden crystal again never extends its timeout.
        if (isHidden(crystal, now - HIDDEN_TICKS)) return;

        ((KeptCrystal) crystal).apex$keep(now, sequence);
        kept.add(crystal);
        lastKeptAt = now;
    }

    public void ticked() {
        ticks++;
    }

    /** Release only crystals whose block action was acknowledged by the server. */
    public void acknowledged(int sequence) {
        forgetSettled(ticks - HIDDEN_TICKS);
        kept.removeIf(crystal -> {
            KeptCrystal state = (KeptCrystal) crystal;
            if (state.apex$sequence() >= sequence) return false;
            state.apex$release();
            return true;
        });
    }

    public <T> T seePast(Supplier<T> lookup) {
        seeingPast = true;
        try {
            return lookup.get();
        } finally {
            seeingPast = false;
        }
    }

    public Predicate<? super Entity> hide(Predicate<? super Entity> predicate) {
        long keptSince = ticks - HIDDEN_TICKS;
        if (!seeingPast || nothingKept(keptSince)) return predicate;
        return entity -> !isHidden(entity, keptSince) && predicate.test(entity);
    }

    /** Ignore local tombstones when checking whether a crystal can be placed above a block. */
    public List<Entity> withoutHidden(List<Entity> entities) {
        long keptSince = ticks - HIDDEN_TICKS;
        for (Entity entity : entities) {
            if (isHidden(entity, keptSince)) {
                List<Entity> shown = new ArrayList<>(entities);
                shown.removeIf(other -> isHidden(other, keptSince));
                return shown;
            }
        }
        return entities;
    }

    public Iterable<Entity> hide(Iterable<Entity> entities) {
        long keptSince = ticks - HIDDEN_TICKS;
        if (nothingKept(keptSince)) return entities;
        return Iterables.filter(entities, entity -> !isHidden(entity, keptSince));
    }

    private void forgetSettled(long keptSince) {
        kept.removeIf(crystal -> crystal.isRemoved() || !isHidden(crystal, keptSince));
    }

    private boolean nothingKept(long keptSince) {
        if (kept.isEmpty()) return true;
        if (lastKeptAt - keptSince <= 0L) {
            kept.clear();
            return true;
        }
        return false;
    }
}
