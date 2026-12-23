package com.apex.client.hud;

import com.apex.client.config.ClientConfig;
import com.apex.client.module.ModuleRegistry;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.client.Minecraft;
import org.lwjgl.glfw.GLFW;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Base64;
import java.util.Comparator;
import java.util.stream.Stream;

/** Portable HUD appearance/layout shares. Gameplay module states are never included. */
public final class HudShareManager {
    private static final String PREFIX = "APEXHUD1:";
    private static final int MAX_PAYLOAD_BYTES = 16_384;
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private HudShareManager() {}

    public static String copyAndSaveShare() {
        try {
            String code = encodeCurrentHud();
            Minecraft client = Minecraft.getInstance();
            GLFW.glfwSetClipboardString(client.getWindow().getWindow(), code);
            Path directory = shareDirectory();
            Files.createDirectories(directory);
            String filename = "apex-hud-" + System.currentTimeMillis() + ".apexhud";
            Files.writeString(directory.resolve(filename), code, StandardCharsets.UTF_8);
            return "HUD share copied and saved: " + filename;
        } catch (Exception exception) {
            return "HUD export failed: " + safeMessage(exception);
        }
    }

    public static String importFromClipboardOrNewestFile() {
        Minecraft client = Minecraft.getInstance();
        try {
            String clipboard = GLFW.glfwGetClipboardString(client.getWindow().getWindow());
            if (clipboard != null && clipboard.startsWith(PREFIX)) {
                applyCode(clipboard.trim());
                ClientConfig.save();
                return "HUD share imported from clipboard.";
            }
        } catch (Exception ignored) {
            // Clipboard may be unavailable; continue with the local share-file fallback.
        }
        try {
            Path directory = shareDirectory();
            if (!Files.isDirectory(directory)) return "No HUD share found. Copy or add a .apexhud file first.";
            Path newest;
            try (Stream<Path> files = Files.list(directory)) {
                newest = files.filter(path -> path.getFileName().toString().endsWith(".apexhud"))
                        .filter(Files::isRegularFile)
                        .max(Comparator.comparingLong(HudShareManager::lastModified)).orElse(null);
            }
            if (newest == null) return "No .apexhud files found in config/apex/hud-shares.";
            applyCode(Files.readString(newest, StandardCharsets.UTF_8).trim());
            ClientConfig.save();
            return "Imported " + newest.getFileName() + ".";
        } catch (Exception exception) {
            return "HUD import failed: " + safeMessage(exception);
        }
    }

    private static String encodeCurrentHud() {
        JsonObject root = new JsonObject();
        root.addProperty("format", "apex-hud");
        root.addProperty("schemaVersion", 1);
        JsonObject hud = new JsonObject();
        hud.addProperty("visible", ModuleRegistry.hudVisible);
        hud.addProperty("style", ModuleRegistry.hudStyle);
        hud.addProperty("accentColor", ModuleRegistry.hudAccentColor);
        hud.addProperty("animations", ModuleRegistry.hudAnimations);
        hud.addProperty("x", ModuleRegistry.hudX);
        hud.addProperty("y", ModuleRegistry.hudY);
        hud.addProperty("scale", ModuleRegistry.hudScale);
        root.add("hud", hud);
        return PREFIX + Base64.getUrlEncoder().withoutPadding()
                .encodeToString(GSON.toJson(root).getBytes(StandardCharsets.UTF_8));
    }

    private static void applyCode(String code) {
        if (code == null || !code.startsWith(PREFIX)) throw new IllegalArgumentException("Invalid Apex HUD share prefix.");
        byte[] bytes = Base64.getUrlDecoder().decode(code.substring(PREFIX.length()));
        if (bytes.length == 0 || bytes.length > MAX_PAYLOAD_BYTES) throw new IllegalArgumentException("Invalid HUD share size.");
        JsonObject root = JsonParser.parseString(new String(bytes, StandardCharsets.UTF_8)).getAsJsonObject();
        if (!root.has("format") || !"apex-hud".equals(root.get("format").getAsString()))
            throw new IllegalArgumentException("This is not an Apex HUD share.");
        if (!root.has("schemaVersion") || root.get("schemaVersion").getAsInt() != 1)
            throw new IllegalArgumentException("Unsupported HUD share version.");
        JsonObject hud = root.getAsJsonObject("hud");
        if (hud == null) throw new IllegalArgumentException("HUD data is missing.");
        int style = hud.has("style") ? hud.get("style").getAsInt() : 0;
        int color = hud.has("accentColor") ? hud.get("accentColor").getAsInt() : 0xFF55DDF5;
        int x = hud.has("x") ? hud.get("x").getAsInt() : 12;
        int y = hud.has("y") ? hud.get("y").getAsInt() : 12;
        float scale = hud.has("scale") ? hud.get("scale").getAsFloat() : 1.0f;
        if (!Float.isFinite(scale)) throw new IllegalArgumentException("HUD scale is invalid.");
        ModuleRegistry.hudStyle = clamp(style, 0, 3);
        ModuleRegistry.hudAccentColor = color | 0xFF000000;
        ModuleRegistry.hudVisible = !hud.has("visible") || hud.get("visible").getAsBoolean();
        ModuleRegistry.hudAnimations = !hud.has("animations") || hud.get("animations").getAsBoolean();
        ModuleRegistry.hudX = clamp(x, 0, 4096);
        ModuleRegistry.hudY = clamp(y, 0, 4096);
        ModuleRegistry.hudScale = Math.max(0.60f, Math.min(1.50f, scale));
    }

    private static Path shareDirectory() {
        return Minecraft.getInstance().gameDirectory.toPath().resolve("config").resolve("apex").resolve("hud-shares");
    }
    private static long lastModified(Path path) {
        try { return Files.getLastModifiedTime(path).toMillis(); }
        catch (IOException ignored) { return 0L; }
    }
    private static int clamp(int value, int min, int max) { return Math.max(min, Math.min(max, value)); }
    private static String safeMessage(Exception exception) {
        String message = exception.getMessage();
        return message == null || message.isBlank() ? exception.getClass().getSimpleName() : message;
    }
}
