package com.apex.client;

import com.apex.client.config.ClientConfig;
import net.minecraft.client.Minecraft;

import java.awt.Desktop;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/** Named, portable snapshots of the complete Apex visual configuration. */
public final class ApexProfileManager {
    private static final Pattern VALID_NAME = Pattern.compile("[A-Za-z0-9][A-Za-z0-9 _-]{0,31}");
    private static final Path DIRECTORY = Minecraft.getInstance().gameDirectory.toPath()
            .resolve("config").resolve("apex-profiles");

    private ApexProfileManager() {}

    public static List<String> profiles() {
        try {
            Files.createDirectories(DIRECTORY);
            try (var files = Files.list(DIRECTORY)) {
                return files.filter(Files::isRegularFile)
                        .map(path -> path.getFileName().toString())
                        .filter(name -> name.toLowerCase(Locale.ROOT).endsWith(".json"))
                        .map(name -> name.substring(0, name.length() - 5))
                        .filter(ApexProfileManager::isValidName)
                        .sorted(String.CASE_INSENSITIVE_ORDER)
                        .toList();
            }
        } catch (IOException error) {
            System.err.println("[Apex] Could not list profiles: " + error.getMessage());
            return List.of();
        }
    }

    public static boolean save(String name) {
        String safe = safeName(name);
        if (safe == null) return false;
        try {
            Files.createDirectories(DIRECTORY);
            String snapshot = ClientConfig.captureSnapshot();
            if (snapshot == null || snapshot.isBlank()) return false;
            Path target = DIRECTORY.resolve(safe + ".json");
            Path temporary = DIRECTORY.resolve(safe + ".json.tmp");
            Files.writeString(temporary, snapshot, StandardCharsets.UTF_8);
            try {
                Files.move(temporary, target, java.nio.file.StandardCopyOption.REPLACE_EXISTING,
                        java.nio.file.StandardCopyOption.ATOMIC_MOVE);
            } catch (java.nio.file.AtomicMoveNotSupportedException ignored) {
                Files.move(temporary, target, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            }
            return true;
        } catch (IOException error) {
            System.err.println("[Apex] Could not save profile: " + error.getMessage());
            return false;
        }
    }

    public static boolean load(String name) {
        String safe = safeName(name);
        if (safe == null) return false;
        Path source = DIRECTORY.resolve(safe + ".json");
        try {
            if (!Files.isRegularFile(source)) return false;
            String snapshot = Files.readString(source, StandardCharsets.UTF_8);
            return ClientConfig.restoreSnapshot(snapshot);
        } catch (IOException error) {
            System.err.println("[Apex] Could not load profile: " + error.getMessage());
            return false;
        }
    }

    public static boolean delete(String name) {
        String safe = safeName(name);
        if (safe == null) return false;
        try {
            return Files.deleteIfExists(DIRECTORY.resolve(safe + ".json"));
        } catch (IOException error) {
            System.err.println("[Apex] Could not delete profile: " + error.getMessage());
            return false;
        }
    }

    public static boolean openFolder() {
        try {
            Files.createDirectories(DIRECTORY);
            if (!Desktop.isDesktopSupported()) return false;
            Desktop.getDesktop().open(DIRECTORY.toFile());
            return true;
        } catch (IOException | UnsupportedOperationException | SecurityException error) {
            System.err.println("[Apex] Could not open profiles folder: " + error.getMessage());
            return false;
        }
    }

    public static boolean isValidName(String name) {
        return name != null && VALID_NAME.matcher(name.trim()).matches();
    }

    private static String safeName(String name) {
        if (!isValidName(name)) return null;
        return name.trim();
    }
}