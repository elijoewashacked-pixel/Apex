package com.apex.client;

import com.apex.client.config.ClientConfig;
import net.minecraft.client.Minecraft;

import java.awt.Desktop;
import java.awt.FileDialog;
import java.awt.Frame;
import java.awt.GraphicsEnvironment;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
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

    /** Import a validated Apex profile JSON file using the operating system picker. */
    public static String importFromDialog() {
        if (GraphicsEnvironment.isHeadless()) return null;
        try {
            FileDialog picker = new FileDialog((Frame) null, "Import Apex Visual Profile", FileDialog.LOAD);
            picker.setFilenameFilter((directory, file) ->
                    file.toLowerCase(Locale.ROOT).endsWith(".json"));
            picker.setVisible(true);
            if (picker.getDirectory() == null || picker.getFile() == null) return null;
            Path source = Path.of(picker.getDirectory(), picker.getFile());
            if (!Files.isRegularFile(source)) return null;
            JsonElement parsed = JsonParser.parseString(Files.readString(source, StandardCharsets.UTF_8));
            if (!parsed.isJsonObject()) return null;
            var root = parsed.getAsJsonObject();
            if (!root.has("configVersion") || !root.has("themeIndex")) return null;

            Files.createDirectories(DIRECTORY);
            String base = source.getFileName().toString().replaceFirst("(?i)\\.json$", "");
            base = base.replaceAll("[^A-Za-z0-9 _-]", "_").trim();
            if (base.isEmpty() || !Character.isLetterOrDigit(base.charAt(0))) base = "Imported " + base;
            if (base.length() > 32) base = base.substring(0, 32).trim();
            String candidate = safeName(base);
            if (candidate == null) candidate = "Imported Profile";
            String unique = candidate;
            int suffix = 2;
            while (Files.exists(DIRECTORY.resolve(unique + ".json"))) {
                String ending = "-" + suffix++;
                unique = candidate.substring(0, Math.min(candidate.length(), 32 - ending.length())) + ending;
            }
            Files.copy(source, DIRECTORY.resolve(unique + ".json"));
            return unique;
        } catch (Exception error) {
            System.err.println("[Apex] Could not import profile: " + error.getMessage());
            return null;
        }
    }

    /** Export a selected profile as a portable JSON file using the OS save dialog. */
    public static boolean exportToDialog(String name) {
        String safe = safeName(name);
        if (safe == null || GraphicsEnvironment.isHeadless()) return false;
        Path source = DIRECTORY.resolve(safe + ".json");
        if (!Files.isRegularFile(source)) return false;
        try {
            FileDialog picker = new FileDialog((Frame) null, "Export Apex Visual Profile", FileDialog.SAVE);
            picker.setFile(safe + ".json");
            picker.setVisible(true);
            if (picker.getDirectory() == null || picker.getFile() == null) return false;
            String fileName = picker.getFile();
            if (!fileName.toLowerCase(Locale.ROOT).endsWith(".json")) fileName += ".json";
            Path target = Path.of(picker.getDirectory(), fileName);
            if (Files.exists(target) && Files.isSameFile(source, target)) return true;
            Files.copy(source, target, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            return true;
        } catch (Exception error) {
            System.err.println("[Apex] Could not export profile: " + error.getMessage());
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