package com.apex.client.config;

import com.apex.client.module.Module;
import com.apex.client.module.ModuleRegistry;
import com.apex.client.gui.ApexTheme;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.client.Minecraft;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/** Persists only visual-client preferences and registered visual/performance modules. */
public final class ClientConfig {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Path FILE = Minecraft.getInstance().gameDirectory.toPath()
            .resolve("config/apex-client.json");

    private ClientConfig() {}

    public static void save() {
        try {
            Files.createDirectories(FILE.getParent());
            JsonObject root = new JsonObject();
            JsonObject modules = new JsonObject();
            for (Module module : ModuleRegistry.all()) {
                modules.addProperty(module.name(), module.enabled());
            }
            root.add("modules", modules);
            root.addProperty("hudAccentColor", ModuleRegistry.hudAccentColor);
            root.addProperty("hudStyle", ModuleRegistry.hudStyle);
            root.addProperty("hudAnimations", ModuleRegistry.hudAnimations);
            root.addProperty("hudVisible", ModuleRegistry.hudVisible);
            root.addProperty("hudModuleListVisible", ModuleRegistry.hudModuleListVisible);
            root.addProperty("hudX", ModuleRegistry.hudX);
            root.addProperty("hudY", ModuleRegistry.hudY);
            root.addProperty("hudScale", ModuleRegistry.hudScale);
            root.addProperty("uiTheme", ModuleRegistry.uiTheme);
            root.addProperty("uiPrimaryColor", ModuleRegistry.uiPrimaryColor);
            root.addProperty("uiSecondaryColor", ModuleRegistry.uiSecondaryColor);
            root.addProperty("fullbrightGamma", ModuleRegistry.fullbrightGamma);
            Files.writeString(FILE, GSON.toJson(root));
        } catch (IOException exception) {
            System.err.println("[Apex] Could not save config: " + exception.getMessage());
        }
    }

    public static void load() {
        if (!Files.exists(FILE)) return;
        try {
            JsonObject root = JsonParser.parseString(Files.readString(FILE)).getAsJsonObject();
            JsonObject modules = root.getAsJsonObject("modules");
            if (modules != null) {
                for (Module module : ModuleRegistry.all()) {
                    if (modules.has(module.name())) {
                        module.setEnabled(modules.get(module.name()).getAsBoolean());
                    }
                }
            }
            if (root.has("hudAccentColor")) ModuleRegistry.hudAccentColor = root.get("hudAccentColor").getAsInt();
            if (root.has("hudStyle")) ModuleRegistry.hudStyle = root.get("hudStyle").getAsInt();
            if (root.has("hudAnimations")) ModuleRegistry.hudAnimations = root.get("hudAnimations").getAsBoolean();
            if (root.has("hudVisible")) ModuleRegistry.hudVisible = root.get("hudVisible").getAsBoolean();
            if (root.has("hudModuleListVisible")) ModuleRegistry.hudModuleListVisible = root.get("hudModuleListVisible").getAsBoolean();
            if (root.has("hudX")) ModuleRegistry.hudX = root.get("hudX").getAsInt();
            if (root.has("hudY")) ModuleRegistry.hudY = root.get("hudY").getAsInt();
            if (root.has("hudScale")) ModuleRegistry.hudScale = root.get("hudScale").getAsFloat();
            if (root.has("uiTheme")) ModuleRegistry.uiTheme = root.get("uiTheme").getAsInt();
            if (root.has("uiPrimaryColor")) ModuleRegistry.uiPrimaryColor = root.get("uiPrimaryColor").getAsInt();
            if (root.has("uiSecondaryColor")) ModuleRegistry.uiSecondaryColor = root.get("uiSecondaryColor").getAsInt();
            if (root.has("fullbrightGamma")) ModuleRegistry.fullbrightGamma = root.get("fullbrightGamma").getAsDouble();

            ModuleRegistry.hudStyle = Math.max(0, Math.min(3, ModuleRegistry.hudStyle));
            ModuleRegistry.uiTheme = Math.max(0, Math.min(ApexTheme.count() - 1, ModuleRegistry.uiTheme));
            ModuleRegistry.hudX = Math.max(0, Math.min(4096, ModuleRegistry.hudX));
            ModuleRegistry.hudY = Math.max(0, Math.min(4096, ModuleRegistry.hudY));
            ModuleRegistry.hudScale = Math.max(0.60f, Math.min(1.50f, ModuleRegistry.hudScale));
            ModuleRegistry.fullbrightGamma = Math.max(1.0, Math.min(15.0, ModuleRegistry.fullbrightGamma));
        } catch (Exception exception) {
            System.err.println("[Apex] Could not load config: " + exception.getMessage());
        }
    }
}
