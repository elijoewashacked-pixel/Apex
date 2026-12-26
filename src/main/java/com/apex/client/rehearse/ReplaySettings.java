package com.apex.client.rehearse;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

/**
 * Conservative capture defaults for low/mid-range PCs.
 * Settings live separately from the main Apex visual configuration.
 */
public final class ReplaySettings {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Path FILE = FabricLoader.getInstance().getConfigDir()
            .resolve("apex-rehearse.json");

    public int configVersion = 1;
    public int sampleIntervalTicks = 1;
    public int entityRangeBlocks = 96;
    public int maxEntitiesPerFrame = 192;
    public int chunkSnapshotRadius = 1;
    public int verticalBandHeight = 48;
    public int maxDurationSeconds = 900;

    private ReplaySettings() {}

    public static synchronized ReplaySettings load() {
        ReplaySettings settings = null;
        try {
            if (Files.isRegularFile(FILE)) {
                settings = GSON.fromJson(Files.readString(FILE, StandardCharsets.UTF_8),
                        ReplaySettings.class);
            }
        } catch (Exception ignored) {
            // A malformed settings file must never prevent the client from loading.
        }

        if (settings == null) settings = new ReplaySettings();
        settings.normalize();
        settings.save();
        return settings;
    }

    private void normalize() {
        configVersion = 1;
        sampleIntervalTicks = clamp(sampleIntervalTicks, 1, 4);
        entityRangeBlocks = clamp(entityRangeBlocks, 16, 256);
        maxEntitiesPerFrame = clamp(maxEntitiesPerFrame, 16, 512);
        chunkSnapshotRadius = clamp(chunkSnapshotRadius, 0, 2);
        verticalBandHeight = clamp(verticalBandHeight, 16, 128);
        verticalBandHeight = Math.max(16, (verticalBandHeight / 16) * 16);
        maxDurationSeconds = clamp(maxDurationSeconds, 30, 3600);
    }

    private void save() {
        Path temporary = FILE.resolveSibling(FILE.getFileName() + ".tmp");
        try {
            Files.createDirectories(FILE.getParent());
            Files.writeString(temporary, GSON.toJson(this), StandardCharsets.UTF_8);
            try {
                Files.move(temporary, FILE, StandardCopyOption.REPLACE_EXISTING,
                        StandardCopyOption.ATOMIC_MOVE);
            } catch (IOException unsupportedAtomicMove) {
                Files.move(temporary, FILE, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException ignored) {
            // Recording remains available with in-memory defaults when config I/O fails.
            try {
                Files.deleteIfExists(temporary);
            } catch (IOException ignoredAgain) {
                // Ignore cleanup failures for a non-critical settings file.
            }
        }
    }

    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }
}
