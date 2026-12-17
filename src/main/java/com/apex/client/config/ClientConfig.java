package com.apex.client.config;

import com.apex.client.module.Module;
import com.apex.client.module.ModuleRegistry;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.client.Minecraft;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

public final class ClientConfig {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Path FILE = Minecraft.getInstance().gameDirectory.toPath().resolve("config/apex-client.json");
    private ClientConfig() {}

    public static void save() {
        try {
            Files.createDirectories(FILE.getParent());
            JsonObject root = new JsonObject();
            JsonObject modules = new JsonObject();
            for (Module module : ModuleRegistry.all()) modules.addProperty(module.name(), module.enabled());
            root.add("modules", modules);
            root.addProperty("blockEspColor", ModuleRegistry.blockEspColor);
            root.addProperty("blockEspColorMode", ModuleRegistry.blockEspColorMode);
            root.addProperty("blockEspRange", ModuleRegistry.blockEspRange);
            root.addProperty("blockEspTracers", ModuleRegistry.blockEspTracers);
            root.addProperty("entityEspColor", ModuleRegistry.entityEspColor);
            root.addProperty("outlineWidth", ModuleRegistry.outlineWidth);
            root.addProperty("renderDistance", ModuleRegistry.renderDistance);
            root.addProperty("triggerDelayMin", ModuleRegistry.triggerDelayMin);
            root.addProperty("triggerDelayMax", ModuleRegistry.triggerDelayMax);
            root.addProperty("containerEspColor", ModuleRegistry.containerEspColor);
            root.addProperty("speedMultiplier", ModuleRegistry.speedMultiplier);
            root.addProperty("highJumpVelocity", ModuleRegistry.highJumpVelocity);
            root.addProperty("flySpeed", ModuleRegistry.flySpeed);
            root.addProperty("freecamSpeed", ModuleRegistry.freecamSpeed);
            root.addProperty("noSlowMultiplier", ModuleRegistry.noSlowMultiplier);
            root.addProperty("velocityMultiplier", ModuleRegistry.velocityMultiplier);
            root.addProperty("reachDistance", ModuleRegistry.reachDistance);
            root.addProperty("auraRange", ModuleRegistry.auraRange);
            root.addProperty("auraDelayTicks", ModuleRegistry.auraDelayTicks);
            root.addProperty("autoClickerDelayTicks", ModuleRegistry.autoClickerDelayTicks);
            root.addProperty("attackCooldownThreshold", ModuleRegistry.attackCooldownThreshold);
            root.addProperty("aimAssistStrength", ModuleRegistry.aimAssistStrength);
            root.addProperty("aimAssistFov", ModuleRegistry.aimAssistFov);
            root.addProperty("aimAssistRange", ModuleRegistry.aimAssistRange);
            root.addProperty("hudAccentColor", ModuleRegistry.hudAccentColor);
            root.addProperty("hudStyle", ModuleRegistry.hudStyle);
            root.addProperty("hudAnimations", ModuleRegistry.hudAnimations);
            root.addProperty("fullbrightGamma", ModuleRegistry.fullbrightGamma);
            root.addProperty("hudShowActiveModules", ModuleRegistry.hudShowActiveModules);
            root.addProperty("hudShowFps", ModuleRegistry.hudShowFps);
            root.addProperty("hudShowPing", ModuleRegistry.hudShowPing);
            root.addProperty("hudShowCoordinates", ModuleRegistry.hudShowCoordinates);
            root.addProperty("hudShowDirection", ModuleRegistry.hudShowDirection);
            root.addProperty("hudShowKeystrokes", ModuleRegistry.hudShowKeystrokes);
            root.addProperty("hudShowTps", ModuleRegistry.hudShowTps);
            root.addProperty("hudShowArmor", ModuleRegistry.hudShowArmor);
            root.add("hudWidgetX", GSON.toJsonTree(ModuleRegistry.hudWidgetX));
            root.add("hudWidgetY", GSON.toJsonTree(ModuleRegistry.hudWidgetY));
            root.addProperty("hudX", ModuleRegistry.hudX);
            root.addProperty("hudY", ModuleRegistry.hudY);
            root.addProperty("hudInfoX", ModuleRegistry.hudInfoX);
            root.addProperty("hudInfoY", ModuleRegistry.hudInfoY);
            root.addProperty("viewmodelMainX", ModuleRegistry.viewmodelMainX);
            root.addProperty("viewmodelMainY", ModuleRegistry.viewmodelMainY);
            root.addProperty("viewmodelMainZ", ModuleRegistry.viewmodelMainZ);
            root.addProperty("viewmodelMainPitch", ModuleRegistry.viewmodelMainPitch);
            root.addProperty("viewmodelMainYaw", ModuleRegistry.viewmodelMainYaw);
            root.addProperty("viewmodelMainRoll", ModuleRegistry.viewmodelMainRoll);
            root.addProperty("viewmodelMainScale", ModuleRegistry.viewmodelMainScale);
            root.addProperty("viewmodelOffX", ModuleRegistry.viewmodelOffX);
            root.addProperty("viewmodelOffY", ModuleRegistry.viewmodelOffY);
            root.addProperty("viewmodelOffZ", ModuleRegistry.viewmodelOffZ);
            root.addProperty("viewmodelOffPitch", ModuleRegistry.viewmodelOffPitch);
            root.addProperty("viewmodelOffYaw", ModuleRegistry.viewmodelOffYaw);
            root.addProperty("viewmodelOffRoll", ModuleRegistry.viewmodelOffRoll);
            root.addProperty("viewmodelOffScale", ModuleRegistry.viewmodelOffScale);
            root.addProperty("viewmodelSwingSpeed", ModuleRegistry.viewmodelSwingSpeed);
            root.addProperty("viewmodelSlowSwing", ModuleRegistry.viewmodelSlowSwing);
            root.add("selectedBlocks", GSON.toJsonTree(ModuleRegistry.selectedBlocks));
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
            if (modules != null) for (Module module : ModuleRegistry.all()) {
                if (modules.has(module.name())) module.setEnabled(modules.get(module.name()).getAsBoolean());
            }
            if (root.has("blockEspColor")) ModuleRegistry.blockEspColor = root.get("blockEspColor").getAsInt();
            if (root.has("blockEspColorMode")) ModuleRegistry.blockEspColorMode = root.get("blockEspColorMode").getAsInt();
            if (root.has("blockEspRange")) ModuleRegistry.blockEspRange = root.get("blockEspRange").getAsInt();
            if (root.has("blockEspTracers")) ModuleRegistry.blockEspTracers = root.get("blockEspTracers").getAsBoolean();
            if (root.has("entityEspColor")) ModuleRegistry.entityEspColor = root.get("entityEspColor").getAsInt();
            if (root.has("outlineWidth")) ModuleRegistry.outlineWidth = root.get("outlineWidth").getAsFloat();
            if (root.has("renderDistance")) ModuleRegistry.renderDistance = root.get("renderDistance").getAsInt();
            if (root.has("triggerDelayMin")) ModuleRegistry.triggerDelayMin = root.get("triggerDelayMin").getAsInt();
            if (root.has("triggerDelayMax")) ModuleRegistry.triggerDelayMax = root.get("triggerDelayMax").getAsInt();
            if (root.has("containerEspColor")) ModuleRegistry.containerEspColor = root.get("containerEspColor").getAsInt();
            if (root.has("speedMultiplier")) ModuleRegistry.speedMultiplier = root.get("speedMultiplier").getAsFloat();
            if (root.has("highJumpVelocity")) ModuleRegistry.highJumpVelocity = root.get("highJumpVelocity").getAsDouble();
            if (root.has("flySpeed")) ModuleRegistry.flySpeed = root.get("flySpeed").getAsFloat();
            if (root.has("freecamSpeed")) ModuleRegistry.freecamSpeed = root.get("freecamSpeed").getAsFloat();
            if (root.has("noSlowMultiplier")) ModuleRegistry.noSlowMultiplier = root.get("noSlowMultiplier").getAsFloat();
            if (root.has("velocityMultiplier")) ModuleRegistry.velocityMultiplier = root.get("velocityMultiplier").getAsFloat();
            if (root.has("reachDistance")) ModuleRegistry.reachDistance = root.get("reachDistance").getAsDouble();
            if (root.has("auraRange")) ModuleRegistry.auraRange = root.get("auraRange").getAsDouble();
            if (root.has("auraDelayTicks")) ModuleRegistry.auraDelayTicks = root.get("auraDelayTicks").getAsInt();
            if (root.has("autoClickerDelayTicks")) ModuleRegistry.autoClickerDelayTicks = root.get("autoClickerDelayTicks").getAsInt();
            if (root.has("attackCooldownThreshold")) ModuleRegistry.attackCooldownThreshold = root.get("attackCooldownThreshold").getAsFloat();
            if (root.has("aimAssistStrength")) ModuleRegistry.aimAssistStrength = root.get("aimAssistStrength").getAsFloat();
            if (root.has("aimAssistFov")) ModuleRegistry.aimAssistFov = root.get("aimAssistFov").getAsFloat();
            if (root.has("aimAssistRange")) ModuleRegistry.aimAssistRange = root.get("aimAssistRange").getAsDouble();
            if (root.has("hudAccentColor")) ModuleRegistry.hudAccentColor = root.get("hudAccentColor").getAsInt();
            if (root.has("hudStyle")) ModuleRegistry.hudStyle = root.get("hudStyle").getAsInt();
            if (root.has("hudAnimations")) ModuleRegistry.hudAnimations = root.get("hudAnimations").getAsBoolean();
            if (root.has("fullbrightGamma")) ModuleRegistry.fullbrightGamma = root.get("fullbrightGamma").getAsDouble();
            if (root.has("hudShowActiveModules")) ModuleRegistry.hudShowActiveModules = root.get("hudShowActiveModules").getAsBoolean();
            if (root.has("hudShowFps")) ModuleRegistry.hudShowFps = root.get("hudShowFps").getAsBoolean();
            if (root.has("hudShowPing")) ModuleRegistry.hudShowPing = root.get("hudShowPing").getAsBoolean();
            if (root.has("hudShowCoordinates")) ModuleRegistry.hudShowCoordinates = root.get("hudShowCoordinates").getAsBoolean();
            if (root.has("hudShowDirection")) ModuleRegistry.hudShowDirection = root.get("hudShowDirection").getAsBoolean();
            if (root.has("hudShowKeystrokes")) ModuleRegistry.hudShowKeystrokes = root.get("hudShowKeystrokes").getAsBoolean();
            if (root.has("hudShowTps")) ModuleRegistry.hudShowTps = root.get("hudShowTps").getAsBoolean();
            if (root.has("hudShowArmor")) ModuleRegistry.hudShowArmor = root.get("hudShowArmor").getAsBoolean();
            boolean hasWidgetPositions = root.has("hudWidgetX") && root.has("hudWidgetY");
            if (hasWidgetPositions) {
                var widgetX = root.getAsJsonArray("hudWidgetX");
                var widgetY = root.getAsJsonArray("hudWidgetY");
                for (int i = 0; i < ModuleRegistry.HUD_WIDGET_COUNT; i++) {
                    if (i < widgetX.size()) ModuleRegistry.hudWidgetX[i] = widgetX.get(i).getAsInt();
                    if (i < widgetY.size()) ModuleRegistry.hudWidgetY[i] = widgetY.get(i).getAsInt();
                }
            }
            if (root.has("hudX")) ModuleRegistry.hudX = root.get("hudX").getAsInt();
            if (root.has("hudY")) ModuleRegistry.hudY = root.get("hudY").getAsInt();
            if (root.has("hudInfoX")) ModuleRegistry.hudInfoX = root.get("hudInfoX").getAsInt();
            if (root.has("hudInfoY")) ModuleRegistry.hudInfoY = root.get("hudInfoY").getAsInt();
            if (!hasWidgetPositions) {
                ModuleRegistry.hudWidgetX[0] = ModuleRegistry.hudX;
                ModuleRegistry.hudWidgetY[0] = ModuleRegistry.hudY;
                for (int i = 1; i < ModuleRegistry.HUD_WIDGET_COUNT; i++) {
                    ModuleRegistry.hudWidgetX[i] = ModuleRegistry.hudInfoX;
                    ModuleRegistry.hudWidgetY[i] = ModuleRegistry.hudInfoY + (i - 1) * 22;
                }
            }
            if (root.has("viewmodelMainX")) ModuleRegistry.viewmodelMainX = root.get("viewmodelMainX").getAsFloat();
            if (root.has("viewmodelMainY")) ModuleRegistry.viewmodelMainY = root.get("viewmodelMainY").getAsFloat();
            if (root.has("viewmodelMainZ")) ModuleRegistry.viewmodelMainZ = root.get("viewmodelMainZ").getAsFloat();
            if (root.has("viewmodelMainPitch")) ModuleRegistry.viewmodelMainPitch = root.get("viewmodelMainPitch").getAsFloat();
            if (root.has("viewmodelMainYaw")) ModuleRegistry.viewmodelMainYaw = root.get("viewmodelMainYaw").getAsFloat();
            if (root.has("viewmodelMainRoll")) ModuleRegistry.viewmodelMainRoll = root.get("viewmodelMainRoll").getAsFloat();
            if (root.has("viewmodelMainScale")) ModuleRegistry.viewmodelMainScale = root.get("viewmodelMainScale").getAsFloat();
            if (root.has("viewmodelOffX")) ModuleRegistry.viewmodelOffX = root.get("viewmodelOffX").getAsFloat();
            if (root.has("viewmodelOffY")) ModuleRegistry.viewmodelOffY = root.get("viewmodelOffY").getAsFloat();
            if (root.has("viewmodelOffZ")) ModuleRegistry.viewmodelOffZ = root.get("viewmodelOffZ").getAsFloat();
            if (root.has("viewmodelOffPitch")) ModuleRegistry.viewmodelOffPitch = root.get("viewmodelOffPitch").getAsFloat();
            if (root.has("viewmodelOffYaw")) ModuleRegistry.viewmodelOffYaw = root.get("viewmodelOffYaw").getAsFloat();
            if (root.has("viewmodelOffRoll")) ModuleRegistry.viewmodelOffRoll = root.get("viewmodelOffRoll").getAsFloat();
            if (root.has("viewmodelOffScale")) ModuleRegistry.viewmodelOffScale = root.get("viewmodelOffScale").getAsFloat();
            if (root.has("viewmodelSwingSpeed")) ModuleRegistry.viewmodelSwingSpeed = root.get("viewmodelSwingSpeed").getAsFloat();
            if (root.has("viewmodelSlowSwing")) ModuleRegistry.viewmodelSlowSwing = root.get("viewmodelSlowSwing").getAsBoolean();

            // Sanitize persisted values, including older configs that used the stronger
            // pre-smoothing aim-assist default.
            ModuleRegistry.hudStyle = Math.max(0, Math.min(4, ModuleRegistry.hudStyle));
            ModuleRegistry.blockEspColorMode = Math.max(0, Math.min(ModuleRegistry.BLOCK_ESP_COLOR_NAMES.length - 1, ModuleRegistry.blockEspColorMode));
            ModuleRegistry.blockEspRange = Math.max(16, Math.min(128, ModuleRegistry.blockEspRange));
            ModuleRegistry.freecamSpeed = Math.max(0.1f, Math.min(3.0f, ModuleRegistry.freecamSpeed));
            ModuleRegistry.aimAssistStrength = Math.max(0.025f, Math.min(0.09f, ModuleRegistry.aimAssistStrength));
            ModuleRegistry.fullbrightGamma = Math.max(1.0, Math.min(15.0, ModuleRegistry.fullbrightGamma));
            ModuleRegistry.viewmodelMainX = finiteClamp(ModuleRegistry.viewmodelMainX, -1.5f, 1.5f, 0.0f);
            ModuleRegistry.viewmodelMainY = finiteClamp(ModuleRegistry.viewmodelMainY, -1.5f, 1.5f, 0.0f);
            ModuleRegistry.viewmodelMainZ = finiteClamp(ModuleRegistry.viewmodelMainZ, -1.5f, 1.5f, 0.0f);
            ModuleRegistry.viewmodelMainPitch = finiteClamp(ModuleRegistry.viewmodelMainPitch, -180.0f, 180.0f, 0.0f);
            ModuleRegistry.viewmodelMainYaw = finiteClamp(ModuleRegistry.viewmodelMainYaw, -180.0f, 180.0f, 0.0f);
            ModuleRegistry.viewmodelMainRoll = finiteClamp(ModuleRegistry.viewmodelMainRoll, -180.0f, 180.0f, 0.0f);
            ModuleRegistry.viewmodelMainScale = finiteClamp(ModuleRegistry.viewmodelMainScale, 0.5f, 2.0f, 1.0f);
            ModuleRegistry.viewmodelOffX = finiteClamp(ModuleRegistry.viewmodelOffX, -1.5f, 1.5f, 0.0f);
            ModuleRegistry.viewmodelOffY = finiteClamp(ModuleRegistry.viewmodelOffY, -1.5f, 1.5f, 0.0f);
            ModuleRegistry.viewmodelOffZ = finiteClamp(ModuleRegistry.viewmodelOffZ, -1.5f, 1.5f, 0.0f);
            ModuleRegistry.viewmodelOffPitch = finiteClamp(ModuleRegistry.viewmodelOffPitch, -180.0f, 180.0f, 0.0f);
            ModuleRegistry.viewmodelOffYaw = finiteClamp(ModuleRegistry.viewmodelOffYaw, -180.0f, 180.0f, 0.0f);
            ModuleRegistry.viewmodelOffRoll = finiteClamp(ModuleRegistry.viewmodelOffRoll, -180.0f, 180.0f, 0.0f);
            ModuleRegistry.viewmodelOffScale = finiteClamp(ModuleRegistry.viewmodelOffScale, 0.5f, 2.0f, 1.0f);
            ModuleRegistry.viewmodelSwingSpeed = finiteClamp(ModuleRegistry.viewmodelSwingSpeed, 0.25f, 3.0f, 1.0f);
            for (int i = 0; i < ModuleRegistry.HUD_WIDGET_COUNT; i++) {
                ModuleRegistry.hudWidgetX[i] = Math.max(0, Math.min(16384, ModuleRegistry.hudWidgetX[i]));
                ModuleRegistry.hudWidgetY[i] = Math.max(0, Math.min(16384, ModuleRegistry.hudWidgetY[i]));
            }
            ModuleRegistry.triggerDelayMin = Math.max(1, Math.min(20, ModuleRegistry.triggerDelayMin));
            ModuleRegistry.triggerDelayMax = Math.max(ModuleRegistry.triggerDelayMin,
                    Math.min(20, ModuleRegistry.triggerDelayMax));
            if (root.has("selectedBlocks")) {
                ModuleRegistry.selectedBlocks.clear();
                root.getAsJsonArray("selectedBlocks").forEach(v -> ModuleRegistry.selectedBlocks.add(v.getAsString()));
            }
        } catch (Exception exception) {
            System.err.println("[Apex] Could not load config: " + exception.getMessage());
        }
    }

    private static float finiteClamp(float value, float min, float max, float fallback) {
        return Float.isFinite(value) ? Math.max(min, Math.min(max, value)) : fallback;
    }
}
