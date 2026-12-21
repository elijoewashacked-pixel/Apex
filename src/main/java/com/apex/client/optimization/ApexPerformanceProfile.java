package com.apex.client.optimization;

import com.google.gson.JsonObject;
import net.minecraft.client.CloudStatus;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.PrioritizeChunkUpdates;
import net.minecraft.client.TextureFilteringMethod;
import net.minecraft.server.level.ParticleStatus;

/** Reversible, dependency-free graphics profile tuned for Minecraft 1.21.11. */
public final class ApexPerformanceProfile {
    private static final String ACTIVE_KEY = "fpsBoostProfileActive";
    private static final String SNAPSHOT_KEY = "fpsBoostProfileSnapshot";

    private static boolean active;
    private static JsonObject snapshot;

    private ApexPerformanceProfile() {}

    public static boolean isApplied() {
        return active && snapshot != null;
    }

    public static String buttonLabel() {
        return isApplied() ? "RESTORE PREVIOUS SETTINGS" : "APPLY FPS BOOST PROFILE";
    }

    public static void toggle(Minecraft client) {
        if (client == null) return;
        if (isApplied()) restore(client);
        else apply(client);
    }

    public static void apply(Minecraft client) {
        if (client == null || isApplied()) return;
        Options options = client.options;
        snapshot = capture(options);
        active = true;

        // Conservative client-side reductions; never alter server or world rules.
        options.renderDistance().set(Math.min(options.renderDistance().get(), 8));
        options.simulationDistance().set(Math.min(options.simulationDistance().get(), 6));
        options.entityDistanceScaling().set(Math.min(options.entityDistanceScaling().get(), 0.75));
        options.entityShadows().set(false);
        options.ambientOcclusion().set(false);
        options.cloudStatus().set(CloudStatus.OFF);
        options.cloudRange().set(Math.min(options.cloudRange().get(), 8));
        options.particles().set(ParticleStatus.MINIMAL);

        // Minecraft 1.21.11 graphics controls.
        options.cutoutLeaves().set(false);
        options.improvedTransparency().set(false);
        options.vignette().set(false);
        options.weatherRadius().set(3);
        options.textureFiltering().set(TextureFilteringMethod.NONE);
        options.maxAnisotropyBit().set(1);
        options.chunkSectionFadeInTime().set(0.0);
        options.prioritizeChunkUpdates().set(PrioritizeChunkUpdates.NEARBY);

        // 1.21.11 applies mipmaps to every block when enabled; reduce texture-memory use.
        options.mipmapLevels().set(Math.min(options.mipmapLevels().get(), 2));
        options.biomeBlendRadius().set(0);
        options.save();
    }

    public static void restore(Minecraft client) {
        if (client == null || !isApplied()) return;
        Options options = client.options;

        options.renderDistance().set(integer(snapshot, "renderDistance", options.renderDistance().get()));
        options.simulationDistance().set(integer(snapshot, "simulationDistance", options.simulationDistance().get()));
        options.entityDistanceScaling().set(decimal(snapshot, "entityDistanceScaling",
                options.entityDistanceScaling().get()));
        options.entityShadows().set(bool(snapshot, "entityShadows", options.entityShadows().get()));
        options.ambientOcclusion().set(bool(snapshot, "ambientOcclusion", options.ambientOcclusion().get()));
        options.cloudStatus().set(enumValue(snapshot, "cloudStatus", CloudStatus.class, options.cloudStatus().get()));
        options.cloudRange().set(integer(snapshot, "cloudRange", options.cloudRange().get()));
        options.particles().set(enumValue(snapshot, "particles", ParticleStatus.class, options.particles().get()));
        options.cutoutLeaves().set(bool(snapshot, "cutoutLeaves", options.cutoutLeaves().get()));
        options.improvedTransparency().set(bool(snapshot, "improvedTransparency",
                options.improvedTransparency().get()));
        options.vignette().set(bool(snapshot, "vignette", options.vignette().get()));
        options.weatherRadius().set(integer(snapshot, "weatherRadius", options.weatherRadius().get()));
        options.textureFiltering().set(enumValue(snapshot, "textureFiltering",
                TextureFilteringMethod.class, options.textureFiltering().get()));
        options.maxAnisotropyBit().set(integer(snapshot, "maxAnisotropyBit",
                options.maxAnisotropyBit().get()));
        options.mipmapLevels().set(integer(snapshot, "mipmapLevels", options.mipmapLevels().get()));
        options.chunkSectionFadeInTime().set(decimal(snapshot, "chunkFade",
                options.chunkSectionFadeInTime().get()));
        options.prioritizeChunkUpdates().set(enumValue(snapshot, "chunkPriority",
                PrioritizeChunkUpdates.class, options.prioritizeChunkUpdates().get()));
        options.biomeBlendRadius().set(integer(snapshot, "biomeBlendRadius",
                options.biomeBlendRadius().get()));

        options.save();
        active = false;
        snapshot = null;
    }

    public static void writeConfig(JsonObject root) {
        root.addProperty(ACTIVE_KEY, isApplied());
        if (isApplied()) root.add(SNAPSHOT_KEY, snapshot.deepCopy());
        else root.remove(SNAPSHOT_KEY);
    }

    public static void loadConfig(JsonObject root) {
        active = root.has(ACTIVE_KEY) && !root.get(ACTIVE_KEY).isJsonNull()
                && root.get(ACTIVE_KEY).getAsBoolean();
        snapshot = active && root.has(SNAPSHOT_KEY) && root.get(SNAPSHOT_KEY).isJsonObject()
                ? root.getAsJsonObject(SNAPSHOT_KEY).deepCopy() : null;
        if (snapshot == null) active = false;
    }

    private static JsonObject capture(Options options) {
        JsonObject saved = new JsonObject();
        saved.addProperty("renderDistance", options.renderDistance().get());
        saved.addProperty("simulationDistance", options.simulationDistance().get());
        saved.addProperty("entityDistanceScaling", options.entityDistanceScaling().get());
        saved.addProperty("entityShadows", options.entityShadows().get());
        saved.addProperty("ambientOcclusion", options.ambientOcclusion().get());
        saved.addProperty("cloudStatus", options.cloudStatus().get().name());
        saved.addProperty("cloudRange", options.cloudRange().get());
        saved.addProperty("particles", options.particles().get().name());
        saved.addProperty("cutoutLeaves", options.cutoutLeaves().get());
        saved.addProperty("improvedTransparency", options.improvedTransparency().get());
        saved.addProperty("vignette", options.vignette().get());
        saved.addProperty("weatherRadius", options.weatherRadius().get());
        saved.addProperty("textureFiltering", options.textureFiltering().get().name());
        saved.addProperty("maxAnisotropyBit", options.maxAnisotropyBit().get());
        saved.addProperty("mipmapLevels", options.mipmapLevels().get());
        saved.addProperty("chunkFade", options.chunkSectionFadeInTime().get());
        saved.addProperty("chunkPriority", options.prioritizeChunkUpdates().get().name());
        saved.addProperty("biomeBlendRadius", options.biomeBlendRadius().get());
        return saved;
    }

    private static boolean bool(JsonObject root, String key, boolean fallback) {
        return root.has(key) && !root.get(key).isJsonNull() ? root.get(key).getAsBoolean() : fallback;
    }

    private static int integer(JsonObject root, String key, int fallback) {
        return root.has(key) && !root.get(key).isJsonNull() ? root.get(key).getAsInt() : fallback;
    }

    private static double decimal(JsonObject root, String key, double fallback) {
        return root.has(key) && !root.get(key).isJsonNull() ? root.get(key).getAsDouble() : fallback;
    }

    private static <E extends Enum<E>> E enumValue(JsonObject root, String key,
                                                    Class<E> type, E fallback) {
        if (!root.has(key) || root.get(key).isJsonNull()) return fallback;
        try {
            return Enum.valueOf(type, root.get(key).getAsString());
        } catch (IllegalArgumentException exception) {
            return fallback;
        }
    }
}
