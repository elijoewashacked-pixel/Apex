package com.apex.client;

import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;

import java.util.HashMap;
import java.util.WeakHashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;

/** Local-only color blending driven by Minecraft's render-state hurt flag. */
public final class HitColorEffect {
    private static final Map<LivingEntityRenderState, Integer> ENTITY_IDS = new WeakHashMap<>();
    private static final Map<Integer, Long> STARTED_AT = new HashMap<>();
    private static final Set<Integer> CURRENTLY_HURT = new HashSet<>();
    private static long lastCleanupNanos;

    private HitColorEffect() {}

    /** Called while the renderer still has access to the actual entity instance. */
    public static void bindEntity(LivingEntityRenderState state, int entityId) {
        ENTITY_IDS.put(state, entityId);
    }

    public static int apply(LivingEntityRenderState state, int originalTint) {
        if (!VisualSettings.hitColorEnabled || state.isInvisibleToPlayer) return originalTint;

        Integer boundId = ENTITY_IDS.get(state);
        if (boundId == null) return originalTint;
        int entityId = boundId;
        long now = System.nanoTime();
        if (state.hasRedOverlay) {
            if (CURRENTLY_HURT.add(entityId)) STARTED_AT.put(entityId, now);
        } else {
            CURRENTLY_HURT.remove(entityId);
        }

        Long start = STARTED_AT.get(entityId);
        if (start == null) return originalTint;

        float envelope = envelope(now - start);
        if (envelope <= 0.001f) {
            if (!state.hasRedOverlay) STARTED_AT.remove(entityId);
            cleanup(now);
            return originalTint;
        }

        float coverage = VisualSettings.hitColorCoverage / 100.0f;
        float opacity = VisualSettings.hitColorOpacity / 100.0f;
        float intensity = VisualSettings.hitColorIntensity / 100.0f;
        float amount = clamp(envelope * coverage * opacity * intensity, 0.0f, 1.0f);
        if (amount <= 0.001f) return originalTint;

        int red = (originalTint >>> 16) & 255;
        int green = (originalTint >>> 8) & 255;
        int blue = originalTint & 255;
        int hitRed = (VisualSettings.hitColor >>> 16) & 255;
        int hitGreen = (VisualSettings.hitColor >>> 8) & 255;
        int hitBlue = VisualSettings.hitColor & 255;

        int outRed, outGreen, outBlue;
        switch (VisualSettings.hitColorBlendMode) {
            case 1 -> {
                outRed = Math.min(255, red + Math.round(hitRed * amount));
                outGreen = Math.min(255, green + Math.round(hitGreen * amount));
                outBlue = Math.min(255, blue + Math.round(hitBlue * amount));
            }
            case 2 -> {
                outRed = Math.round(red * (1.0f - amount + amount * hitRed / 255.0f));
                outGreen = Math.round(green * (1.0f - amount + amount * hitGreen / 255.0f));
                outBlue = Math.round(blue * (1.0f - amount + amount * hitBlue / 255.0f));
            }
            default -> {
                outRed = Math.round(red * (1.0f - amount) + hitRed * amount);
                outGreen = Math.round(green * (1.0f - amount) + hitGreen * amount);
                outBlue = Math.round(blue * (1.0f - amount) + hitBlue * amount);
            }
        }
        cleanup(now);
        return (originalTint & 0xFF000000) | (clamp255(outRed) << 16)
                | (clamp255(outGreen) << 8) | clamp255(outBlue);
    }

    private static float envelope(long elapsedNanos) {
        float fadeIn = VisualSettings.hitColorFadeInMs / 1000.0f;
        float hold = VisualSettings.hitColorDurationMs / 1000.0f;
        float fadeOut = VisualSettings.hitColorFadeOutMs / 1000.0f;
        float elapsed = Math.max(0.0f, elapsedNanos / 1_000_000_000.0f);
        float value;
        if (fadeIn > 0.0f && elapsed < fadeIn) {
            value = elapsed / fadeIn;
        } else if (elapsed < fadeIn + hold) {
            value = 1.0f;
        } else if (fadeOut > 0.0f && elapsed < fadeIn + hold + fadeOut) {
            value = 1.0f - (elapsed - fadeIn - hold) / fadeOut;
        } else {
            value = 0.0f;
        }
        if (VisualSettings.hitColorSmoothTransitions) {
            value = value * value * (3.0f - 2.0f * value);
        }
        return clamp(value, 0.0f, 1.0f);
    }

    private static void cleanup(long now) {
        if (now - lastCleanupNanos < 1_000_000_000L && STARTED_AT.size() < 256) return;
        lastCleanupNanos = now;
        long expiry = (VisualSettings.hitColorFadeInMs + VisualSettings.hitColorDurationMs
                + VisualSettings.hitColorFadeOutMs + 1000L) * 1_000_000L;
        Iterator<Map.Entry<Integer, Long>> iterator = STARTED_AT.entrySet().iterator();
        while (iterator.hasNext()) {
            Map.Entry<Integer, Long> entry = iterator.next();
            if (now - entry.getValue() > expiry) {
                CURRENTLY_HURT.remove(entry.getKey());
                iterator.remove();
            }
        }
        while (STARTED_AT.size() > 256) {
            Integer first = STARTED_AT.keySet().iterator().next();
            STARTED_AT.remove(first);
            CURRENTLY_HURT.remove(first);
        }
    }

    private static float clamp(float value, float min, float max) {
        return Math.max(min, Math.min(max, value));
    }
    private static int clamp255(int value) {
        return Math.max(0, Math.min(255, value));
    }
}
