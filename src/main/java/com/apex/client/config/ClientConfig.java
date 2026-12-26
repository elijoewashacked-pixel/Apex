package com.apex.client.config;

import com.apex.client.VisualSettings;
import com.apex.client.gui.ApexClassicTheme;
import com.apex.client.optimization.ApexPerformanceProfile;
import com.apex.client.HudElementId;
import com.apex.client.ArmorHudSlotId;
import com.apex.client.ArmorHudSlotSettings;
import com.apex.client.HudElementSettings;
import com.apex.client.HudAnchorMode;
import com.apex.client.CustomHudRegistry;
import com.apex.client.ApexCinematicCamera;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.client.Minecraft;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.AtomicMoveNotSupportedException;

public final class ClientConfig {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final int CURRENT_CONFIG_VERSION = 20;
    private static final Path CONFIG_DIR = Minecraft.getInstance().gameDirectory.toPath().resolve("config");
    private static final Path FILE = CONFIG_DIR.resolve("apex-visuals.json");
    private static final Path PRESET_DIR = CONFIG_DIR.resolve("apex-presets");
    private static final boolean[] PRESET_CHECKED = new boolean[4];
    private static final boolean[] PRESET_EXISTS = new boolean[4];

    private ClientConfig() {}

    public static void save() {
        try {
            Files.createDirectories(FILE.getParent());
            JsonObject root = readExistingRootForSave();
            root.addProperty("themeIndex", VisualSettings.themeIndex);
            root.addProperty("accentColor", VisualSettings.accentColor);
            root.addProperty("secondaryColor", VisualSettings.secondaryColor);
            root.addProperty("neonHudEnabled", VisualSettings.neonHudEnabled);
            root.addProperty("neonHudDynamic", VisualSettings.neonHudDynamic);
            root.addProperty("neonHudBackgrounds", VisualSettings.neonHudBackgrounds);
            root.addProperty("neonHudGlow", VisualSettings.neonHudGlow);
            root.addProperty("crosshairColor", VisualSettings.crosshairColor);
            root.addProperty("cinematicSmoothingEnabled", VisualSettings.cinematicSmoothingEnabled);
            root.addProperty("cinematicSmoothing", VisualSettings.cinematicSmoothing);
            root.addProperty("cinematicFovEnabled", VisualSettings.cinematicFovEnabled);
            root.addProperty("cinematicFov", VisualSettings.cinematicFov);
            root.addProperty("zoomEnabled", VisualSettings.zoomEnabled);
            root.addProperty("zoomStrength", VisualSettings.zoomStrength);
            root.addProperty("zoomSmooth", VisualSettings.zoomSmooth);
            root.addProperty("zoomSensitivity", VisualSettings.zoomSensitivity);
            root.addProperty("crystalOptimizerEnabled", VisualSettings.crystalOptimizerEnabled);
            root.addProperty("crystalOptimizerKeepRender", VisualSettings.crystalOptimizerKeepRender);
            root.addProperty("foodHudEnabled", VisualSettings.foodHudEnabled);
            root.addProperty("foodHudShowFoodPreview", VisualSettings.foodHudShowFoodPreview);
            root.addProperty("foodHudShowSaturation", VisualSettings.foodHudShowSaturation);
            root.addProperty("foodHudColor", VisualSettings.foodHudColor);
            root.addProperty("chatSearchEnabled", VisualSettings.chatSearchEnabled);
            root.addProperty("chatHistoryEnabled", VisualSettings.chatHistoryEnabled);
            root.add("cinematicKeyframes", ApexCinematicCamera.toJsonArray());
            root.addProperty("moduleIconColorMode", VisualSettings.moduleIconColorMode);

            root.addProperty("hudEnabled", VisualSettings.hudEnabled);
            root.addProperty("armorHudEnabled", VisualSettings.armorHudEnabled);
            root.addProperty("armorHudX", VisualSettings.armorHudX);
            root.addProperty("armorHudY", VisualSettings.armorHudY);
            root.addProperty("armorHudScale", VisualSettings.armorHudScale);
            root.addProperty("armorHudSpacing", VisualSettings.armorHudSpacing);
            root.addProperty("armorHudDurability", VisualSettings.armorHudDurability);
            root.addProperty("armorHudDurabilityNumbers", VisualSettings.armorHudDurabilityNumbers);
            root.addProperty("armorHudBackground", VisualSettings.armorHudBackground);
            root.addProperty("armorHudBackgroundOpacity", VisualSettings.armorHudBackgroundOpacity);
            root.addProperty("armorHudVerticalLayout", VisualSettings.armorHudVerticalLayout);
            root.addProperty("armorHudVerticalNumbersLeft", VisualSettings.armorHudVerticalNumbersLeft);
            root.addProperty("armorHudHorizontalNumbersAbove", VisualSettings.armorHudHorizontalNumbersAbove);
            root.addProperty("armorHudShowItems", VisualSettings.armorHudShowItems);
            root.addProperty("armorHudShowMainHand", VisualSettings.armorHudShowMainHand);
            root.addProperty("armorHudShowOffhand", VisualSettings.armorHudShowOffhand);
            root.addProperty("armorHudShowArrows", VisualSettings.armorHudShowArrows);
            root.addProperty("armorHudNormalArrowsEnabled", VisualSettings.armorHudNormalArrowsEnabled);
            root.addProperty("armorHudSpectralArrowsEnabled", VisualSettings.armorHudSpectralArrowsEnabled);
            root.addProperty("armorHudTippedArrowsEnabled", VisualSettings.armorHudTippedArrowsEnabled);
            root.addProperty("armorHudHideEmptySlots", VisualSettings.armorHudHideEmptySlots);
            root.addProperty("armorHudAutoColors", VisualSettings.armorHudAutoColors);
            root.addProperty("armorHudLowWarnings", VisualSettings.armorHudLowWarnings);
            root.addProperty("armorHudBarTrack", VisualSettings.armorHudBarTrack);
            root.addProperty("armorHudVerticalSpacing", VisualSettings.armorHudVerticalSpacing);
            root.addProperty("armorHudIconSize", VisualSettings.armorHudIconSize);
            root.addProperty("armorHudBarWidth", VisualSettings.armorHudBarWidth);
            root.addProperty("armorHudBarThickness", VisualSettings.armorHudBarThickness);
            root.addProperty("armorHudTextScale", VisualSettings.armorHudTextScale);
            root.addProperty("armorHudTextColor", VisualSettings.armorHudTextColor);
            root.addProperty("armorHudDurabilityColor", VisualSettings.armorHudDurabilityColor);
            root.addProperty("armorHudBackgroundColor", VisualSettings.armorHudBackgroundColor);
            root.addProperty("armorHudHelmetEnabled", VisualSettings.armorHudHelmetEnabled);
            root.addProperty("armorHudChestEnabled", VisualSettings.armorHudChestEnabled);
            root.addProperty("armorHudLeggingsEnabled", VisualSettings.armorHudLeggingsEnabled);
            root.addProperty("armorHudBootsEnabled", VisualSettings.armorHudBootsEnabled);
            root.addProperty("armorHudMainHandEnabled", VisualSettings.armorHudMainHandEnabled);
            root.addProperty("armorHudOffhandEnabled", VisualSettings.armorHudOffhandEnabled);
            root.addProperty("armorHudIndependentPiecesEnabled", VisualSettings.armorHudIndependentPiecesEnabled);
            JsonObject armorHudPieces = root.has("armorHudPieces") && root.get("armorHudPieces").isJsonObject()
                    ? root.getAsJsonObject("armorHudPieces") : new JsonObject();
            for (ArmorHudSlotId id : ArmorHudSlotId.values()) {
                ArmorHudSlotSettings settings = VisualSettings.armorHudPiece(id);
                JsonObject piece = new JsonObject();
                piece.addProperty("x", settings.x);
                piece.addProperty("y", settings.y);
                piece.addProperty("scale", settings.scale);
                piece.addProperty("positionConfigured", settings.positionConfigured);
                piece.addProperty("horizontalAnchor", settings.horizontalAnchor.name());
                piece.addProperty("verticalAnchor", settings.verticalAnchor.name());
                piece.addProperty("resolvedHorizontalAnchor", settings.resolvedHorizontalAnchor.name());
                piece.addProperty("resolvedVerticalAnchor", settings.resolvedVerticalAnchor.name());
                piece.addProperty("showDurabilityText", settings.showDurabilityText);
                piece.addProperty("showDurabilityBar", settings.showDurabilityBar);
                piece.addProperty("showItemIcon", settings.showItemIcon);
                piece.addProperty("iconSize", settings.iconSize);
                piece.addProperty("textColor", settings.textColor);
                piece.addProperty("barColor", settings.barColor);
                piece.addProperty("barWidth", settings.barWidth);
                piece.addProperty("barThickness", settings.barThickness);
                armorHudPieces.add(id.configKey(), piece);
            }
            root.add("armorHudPieces", armorHudPieces);
            root.addProperty("scoreboardEnabled", VisualSettings.scoreboardEnabled);
            root.addProperty("scoreboardScale", VisualSettings.scoreboardScale);
            root.addProperty("scoreboardX", VisualSettings.scoreboardX);
            root.addProperty("scoreboardY", VisualSettings.scoreboardY);
            root.addProperty("combineMouseButtonsWithKeystrokes", VisualSettings.combineMouseButtonsWithKeystrokes);
            root.addProperty("inputHudShowW", VisualSettings.inputHudShowW);
            root.addProperty("inputHudShowA", VisualSettings.inputHudShowA);
            root.addProperty("inputHudShowS", VisualSettings.inputHudShowS);
            root.addProperty("inputHudShowD", VisualSettings.inputHudShowD);
            root.addProperty("inputHudShowSpace", VisualSettings.inputHudShowSpace);
            root.addProperty("inputHudShowLmb", VisualSettings.inputHudShowLmb);
            root.addProperty("inputHudShowRmb", VisualSettings.inputHudShowRmb);
            root.addProperty("inputHudShowCps", VisualSettings.inputHudShowCps);
            root.addProperty("inputHudShowMouseSensor", VisualSettings.inputHudShowMouseSensor);
            root.addProperty("inputHudWShape", VisualSettings.inputHudWShape);
            root.addProperty("inputHudAShape", VisualSettings.inputHudAShape);
            root.addProperty("inputHudSShape", VisualSettings.inputHudSShape);
            root.addProperty("inputHudDShape", VisualSettings.inputHudDShape);
            root.addProperty("inputHudSpaceShape", VisualSettings.inputHudSpaceShape);
            root.addProperty("inputHudLmbShape", VisualSettings.inputHudLmbShape);
            root.addProperty("inputHudRmbShape", VisualSettings.inputHudRmbShape);
            root.addProperty("inputHudMouseSensorShape", VisualSettings.inputHudMouseSensorShape);
            root.addProperty("inputHudMouseDotShape", VisualSettings.inputHudMouseDotShape);
            root.addProperty("inputHudCpsShape", VisualSettings.inputHudCpsShape);
            root.addProperty("inputHudIdleColor", VisualSettings.inputHudIdleColor);
            root.addProperty("inputHudPressedColor", VisualSettings.inputHudPressedColor);
            root.addProperty("mouseTrackerSensitivity", VisualSettings.mouseTrackerSensitivity);
            root.addProperty("keystrokesIdleColor", VisualSettings.keystrokesIdleColor);
            root.addProperty("keystrokesPressedColor", VisualSettings.keystrokesPressedColor);
            root.addProperty("keystrokesUseThemeColor", VisualSettings.keystrokesUseThemeColor);
            root.addProperty("snaplookEnabled", VisualSettings.snaplookEnabled);
            root.addProperty("snaplookKeyCode", VisualSettings.snaplookKeyCode);
            root.addProperty("freelookEnabled", VisualSettings.freelookEnabled);
            root.addProperty("freelookKeyCode", VisualSettings.freelookKeyCode);
            root.addProperty("freelookToggleKeyCode", VisualSettings.freelookToggleKeyCode);
            root.remove("freelookLimitYaw");
            root.remove("freelookYawLimit");
            root.addProperty("freecamEnabled", VisualSettings.freecamEnabled);
            root.addProperty("freecamKeyCode", VisualSettings.freecamKeyCode);
            root.addProperty("freecamMovementKeyCode", VisualSettings.freecamMovementKeyCode);
            root.addProperty("freecamSpeed", VisualSettings.freecamSpeed);
            root.remove("freelookSmoothReturn");
            root.remove("freelookReturnDuration");
            root.addProperty("fullbrightEnabled", VisualSettings.fullbrightEnabled);
            root.addProperty("hudBackground", VisualSettings.hudBackground);
            root.addProperty("hudDynamicColor", VisualSettings.hudDynamicColor);
            root.addProperty("hudFade", VisualSettings.hudFade);
            root.addProperty("hudShowFps", VisualSettings.hudShowFps);
            root.addProperty("hudShowCoordinates", VisualSettings.hudShowCoordinates);
            root.addProperty("hudShowPing", VisualSettings.hudShowPing);
            root.addProperty("hudShowWorldTime", VisualSettings.hudShowWorldTime);
            root.addProperty("hudShowBiome", VisualSettings.hudShowBiome);
            JsonObject hudElements = root.has("hudElements") && root.get("hudElements").isJsonObject()
                    ? root.getAsJsonObject("hudElements") : new JsonObject();
            for (HudElementId id : HudElementId.values()) {
                HudElementSettings settings = VisualSettings.hudElement(id);
                JsonObject element = hudElements.has(id.configKey())
                        && hudElements.get(id.configKey()).isJsonObject()
                        ? hudElements.getAsJsonObject(id.configKey()) : new JsonObject();
                element.addProperty("enabled", settings.enabled);
                element.addProperty("x", settings.x);
                element.addProperty("y", settings.y);
                element.addProperty("scale", settings.scale);
                element.addProperty("opacity", settings.opacity);
                element.addProperty("backgroundEnabled", settings.backgroundEnabled);
                element.addProperty("backgroundOpacity", settings.backgroundOpacity);
                element.addProperty("useThemeColor", settings.useThemeColor);
                element.addProperty("dynamicColor", settings.dynamicColor);
                element.addProperty("textColor", settings.textColor);
                element.addProperty("fade", settings.fade);
                element.addProperty("alignment", settings.alignment);
                element.addProperty("horizontalAnchor", settings.horizontalAnchor.name());
                element.addProperty("verticalAnchor", settings.verticalAnchor.name());
                element.addProperty("resolvedHorizontalAnchor", settings.resolvedHorizontalAnchor.name());
                element.addProperty("resolvedVerticalAnchor", settings.resolvedVerticalAnchor.name());
                element.addProperty("anchorSettingsConfigured", settings.anchorSettingsConfigured);
                hudElements.add(id.configKey(), element);
            }
            root.add("hudElements", hudElements);
            com.google.gson.JsonArray favoriteHudElements = new com.google.gson.JsonArray();
            for (HudElementId id : HudElementId.values()) {
                if (VisualSettings.favoriteHudElements.contains(id.configKey())) favoriteHudElements.add(id.configKey());
            }
            root.add("favoriteHudElements", favoriteHudElements);
            root.add("customHudModules", CustomHudRegistry.toJson());

            root.addProperty("customCrosshairEnabled", VisualSettings.customCrosshairEnabled);
            root.addProperty("crosshairStyle", VisualSettings.crosshairStyle);
            root.addProperty("crosshairSize", VisualSettings.crosshairSize);
            root.addProperty("crosshairGap", VisualSettings.crosshairGap);
            root.addProperty("crosshairThickness", VisualSettings.crosshairThickness);
            root.addProperty("crosshairOpacity", VisualSettings.crosshairOpacity);
            root.addProperty("crosshairPixelMode", VisualSettings.crosshairPixelMode);
            root.addProperty("crosshairPixelScale", VisualSettings.crosshairPixelScale);
            root.addProperty("crosshairPixelOpacity", VisualSettings.crosshairPixelOpacity);
            root.addProperty("crosshairPixelBrushColor", VisualSettings.crosshairPixelBrushColor);
            root.add("crosshairPixelColors", GSON.toJsonTree(VisualSettings.crosshairPixelColors));
            root.addProperty("hudOpacity", VisualSettings.hudOpacity);
            root.addProperty("hudScale", VisualSettings.hudScale);
            root.addProperty("hudX", VisualSettings.hudX);
            root.addProperty("hudY", VisualSettings.hudY);
            root.addProperty("hudFpsX", VisualSettings.hudFpsX);
            root.addProperty("hudFpsY", VisualSettings.hudFpsY);
            root.addProperty("hudFpsScale", VisualSettings.hudFpsScale);
            root.addProperty("hudCoordinatesX", VisualSettings.hudCoordinatesX);
            root.addProperty("hudCoordinatesY", VisualSettings.hudCoordinatesY);
            root.addProperty("hudCoordinatesScale", VisualSettings.hudCoordinatesScale);
            root.addProperty("hudPingX", VisualSettings.hudPingX);
            root.addProperty("hudPingY", VisualSettings.hudPingY);
            root.addProperty("hudPingScale", VisualSettings.hudPingScale);
            root.addProperty("hudWorldTimeX", VisualSettings.hudWorldTimeX);
            root.addProperty("hudWorldTimeY", VisualSettings.hudWorldTimeY);
            root.addProperty("hudWorldTimeScale", VisualSettings.hudWorldTimeScale);
            root.addProperty("hudBiomeX", VisualSettings.hudBiomeX);
            root.addProperty("hudBiomeY", VisualSettings.hudBiomeY);
            root.addProperty("hudBiomeScale", VisualSettings.hudBiomeScale);

            root.addProperty("animationsEnabled", VisualSettings.animationsEnabled);
            root.addProperty("reducedMotion", VisualSettings.reducedMotion);
            root.addProperty("glassBlur", VisualSettings.glassBlur);
            root.addProperty("glassBlurStrength", VisualSettings.glassBlurStrength);
            root.addProperty("motionBlurEnabled", VisualSettings.motionBlurEnabled);
            root.addProperty("motionBlurStrength", VisualSettings.motionBlurStrength);
            root.addProperty("gtaInterface", VisualSettings.gtaInterface);
            root.addProperty("animationSpeed", VisualSettings.animationSpeed);
            root.addProperty("uiSurfaceOpacity", VisualSettings.uiSurfaceOpacity);
            root.addProperty("uiCornerScale", VisualSettings.uiCornerScale);
            root.addProperty("lightweightUi", VisualSettings.lightweightUi);
            root.addProperty("connectionEnabled", VisualSettings.connectionEnabled);
            root.addProperty("adaptiveRenderDistance", VisualSettings.adaptiveRenderDistance);
            root.addProperty("adaptiveTargetFps", VisualSettings.adaptiveTargetFps);
            root.addProperty("adaptiveMinRenderDistance", VisualSettings.adaptiveMinRenderDistance);
            root.addProperty("adaptiveMaxRenderDistance", VisualSettings.adaptiveMaxRenderDistance);

            root.addProperty("viewmodelX", VisualSettings.viewmodelX);
            root.addProperty("viewmodelY", VisualSettings.viewmodelY);
            root.addProperty("viewmodelZ", VisualSettings.viewmodelZ);
            root.addProperty("viewmodelRotationX", VisualSettings.viewmodelRotationX);
            root.addProperty("viewmodelRotationY", VisualSettings.viewmodelRotationY);
            root.addProperty("viewmodelRotationZ", VisualSettings.viewmodelRotationZ);
            root.addProperty("viewmodelScale", VisualSettings.viewmodelScale);
            root.addProperty("offhandViewmodelX", VisualSettings.offhandViewmodelX);
            root.addProperty("offhandViewmodelY", VisualSettings.offhandViewmodelY);
            root.addProperty("offhandViewmodelZ", VisualSettings.offhandViewmodelZ);
            root.addProperty("offhandViewmodelRotationX", VisualSettings.offhandViewmodelRotationX);
            root.addProperty("offhandViewmodelRotationY", VisualSettings.offhandViewmodelRotationY);
            root.addProperty("offhandViewmodelRotationZ", VisualSettings.offhandViewmodelRotationZ);
            root.addProperty("offhandViewmodelScale", VisualSettings.offhandViewmodelScale);
            root.addProperty("swingIntensity", VisualSettings.swingIntensity);
            root.addProperty("swingSpeed", VisualSettings.swingSpeed);
            root.addProperty("swingDuration", VisualSettings.swingDuration);
            root.addProperty("swingDepth", VisualSettings.swingDepth);
            root.addProperty("swingPitch", VisualSettings.swingPitch);
            root.addProperty("swingSmoothness", VisualSettings.swingSmoothness);
            root.addProperty("swingTransitionSpeed", VisualSettings.swingTransitionSpeed);
            root.addProperty("hitColorEnabled", VisualSettings.hitColorEnabled);
            root.addProperty("hitColor", VisualSettings.hitColor);
            root.addProperty("hitColorCoverage", VisualSettings.hitColorCoverage);
            root.addProperty("hitColorOpacity", VisualSettings.hitColorOpacity);
            root.addProperty("hitColorIntensity", VisualSettings.hitColorIntensity);
            root.addProperty("hitColorFadeInMs", VisualSettings.hitColorFadeInMs);
            root.addProperty("hitColorDurationMs", VisualSettings.hitColorDurationMs);
            root.addProperty("hitColorFadeOutMs", VisualSettings.hitColorFadeOutMs);
            root.addProperty("hitColorSmoothTransitions", VisualSettings.hitColorSmoothTransitions);
            root.addProperty("hitColorBlendMode", VisualSettings.hitColorBlendMode);
            ApexPerformanceProfile.writeConfig(root);
            root.addProperty("configVersion", CURRENT_CONFIG_VERSION);

            writeAtomically(FILE, GSON.toJson(root));
        } catch (IOException | RuntimeException exception) {
            System.err.println("[Apex] Could not save visual settings safely: " + exception.getMessage());
        }
    }

    public static void load() {
        loadFrom(FILE);
    }

    /** Capture the complete current JSON state for editor undo/discard transactions. */
    public static String captureSnapshot() {
        save();
        try {
            return Files.isRegularFile(FILE) ? Files.readString(FILE, StandardCharsets.UTF_8) : null;
        } catch (IOException exception) {
            System.err.println("[Apex] Could not capture settings snapshot: " + exception.getMessage());
            return null;
        }
    }

    /** Restore a previously captured, validated JSON snapshot without resetting defaults. */
    public static boolean restoreSnapshot(String snapshot) {
        if (snapshot == null || snapshot.isBlank()) return false;
        Path temporary = FILE.resolveSibling(FILE.getFileName() + ".snapshot");
        try {
            var parsed = JsonParser.parseString(snapshot);
            if (!parsed.isJsonObject()) return false;
            writeAtomically(temporary, snapshot);
            loadFrom(temporary);
            writeAtomically(FILE, snapshot);
            return true;
        } catch (Exception exception) {
            System.err.println("[Apex] Could not restore settings snapshot: " + exception.getMessage());
            return false;
        } finally {
            try {
                Files.deleteIfExists(temporary);
            } catch (IOException ignored) {
                // The actual configuration remains intact if temporary cleanup fails.
            }
        }
    }

    public static boolean hasPreset(int slot) {
        if (!validSlot(slot)) return false;
        if (!PRESET_CHECKED[slot]) {
            PRESET_EXISTS[slot] = Files.isRegularFile(presetFile(slot));
            PRESET_CHECKED[slot] = true;
        }
        return PRESET_EXISTS[slot];
    }

    public static void savePreset(int slot) {
        if (!validSlot(slot)) return;
        save();
        try {
            Files.createDirectories(PRESET_DIR);
            Files.copy(FILE, presetFile(slot), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            PRESET_EXISTS[slot] = true;
            PRESET_CHECKED[slot] = true;
        } catch (IOException exception) {
            System.err.println("[Apex] Could not save preset " + slot + ": " + exception.getMessage());
        }
    }

    public static void loadPreset(int slot) {
        if (!validSlot(slot) || !Files.isRegularFile(presetFile(slot))) return;
        loadFrom(presetFile(slot));
        save();
    }

    private static boolean validSlot(int slot) {
        return slot >= 1 && slot <= 3;
    }

    private static Path presetFile(int slot) {
        return PRESET_DIR.resolve("preset-" + slot + ".json");
    }

    private static void loadFrom(Path source) {
        if (!Files.exists(source)) return;
        try {
            JsonObject root = parseConfigObject(source);
            int storedVersion = integer(root, "configVersion", 1);
            if (source.equals(FILE)) ApexPerformanceProfile.loadConfig(root);
            if (source.equals(FILE) && storedVersion < CURRENT_CONFIG_VERSION) {
                backupBeforeMigration(source, storedVersion);
            }
            VisualSettings.themeIndex = ApexClassicTheme.normalizeSelectableIndex(integer(root, "themeIndex", VisualSettings.themeIndex));
            VisualSettings.accentColor = integer(root, "accentColor", VisualSettings.accentColor);
            VisualSettings.secondaryColor = integer(root, "secondaryColor", VisualSettings.secondaryColor);
            VisualSettings.neonHudEnabled = bool(root, "neonHudEnabled", VisualSettings.neonHudEnabled);
            VisualSettings.neonHudDynamic = bool(root, "neonHudDynamic", VisualSettings.neonHudDynamic);
            VisualSettings.neonHudBackgrounds = bool(root, "neonHudBackgrounds", VisualSettings.neonHudBackgrounds);
            VisualSettings.neonHudGlow = decimal(root, "neonHudGlow", VisualSettings.neonHudGlow);
            VisualSettings.crosshairColor = integer(root, "crosshairColor", VisualSettings.crosshairColor);
            // Rebrand the former built-in pink defaults to Apex black/red without overwriting
            // any colors the player deliberately customized.
            if (storedVersion < 11) {
                if (VisualSettings.accentColor == 0xFFFF4FCB) VisualSettings.accentColor = 0xFFE50914;
                if (VisualSettings.secondaryColor == 0xFFB56CFF) VisualSettings.secondaryColor = 0xFFA8000B;
                if (VisualSettings.crosshairColor == 0xFFFF4FCB) VisualSettings.crosshairColor = 0xFFE50914;
            }
            VisualSettings.cinematicSmoothingEnabled = bool(root, "cinematicSmoothingEnabled", VisualSettings.cinematicSmoothingEnabled);
            VisualSettings.cinematicSmoothing = decimal(root, "cinematicSmoothing", VisualSettings.cinematicSmoothing);
            VisualSettings.cinematicFovEnabled = bool(root, "cinematicFovEnabled", VisualSettings.cinematicFovEnabled);
            VisualSettings.cinematicFov = decimal(root, "cinematicFov", VisualSettings.cinematicFov);
            VisualSettings.zoomEnabled = bool(root, "zoomEnabled", VisualSettings.zoomEnabled);
            VisualSettings.zoomStrength = decimal(root, "zoomStrength", VisualSettings.zoomStrength);
            VisualSettings.zoomSmooth = bool(root, "zoomSmooth", VisualSettings.zoomSmooth);
            VisualSettings.zoomSensitivity = decimal(root, "zoomSensitivity", VisualSettings.zoomSensitivity);
            VisualSettings.crystalOptimizerEnabled = bool(root, "crystalOptimizerEnabled", VisualSettings.crystalOptimizerEnabled);
            VisualSettings.crystalOptimizerKeepRender = bool(root, "crystalOptimizerKeepRender", VisualSettings.crystalOptimizerKeepRender);
            VisualSettings.foodHudEnabled = bool(root, "foodHudEnabled", VisualSettings.foodHudEnabled);
            VisualSettings.foodHudShowFoodPreview = bool(root, "foodHudShowFoodPreview", VisualSettings.foodHudShowFoodPreview);
            VisualSettings.foodHudShowSaturation = bool(root, "foodHudShowSaturation", VisualSettings.foodHudShowSaturation);
            VisualSettings.foodHudColor = integer(root, "foodHudColor", VisualSettings.foodHudColor) | 0xFF000000;
            VisualSettings.chatSearchEnabled = bool(root, "chatSearchEnabled", VisualSettings.chatSearchEnabled);
            VisualSettings.chatHistoryEnabled = bool(root, "chatHistoryEnabled", VisualSettings.chatHistoryEnabled);
            ApexCinematicCamera.loadKeyframes(root.has("cinematicKeyframes")
                    && root.get("cinematicKeyframes").isJsonArray()
                    ? root.getAsJsonArray("cinematicKeyframes") : null);
            VisualSettings.moduleIconColorMode = Math.max(0, Math.min(1, integer(root, "moduleIconColorMode", VisualSettings.moduleIconColorMode)));

            VisualSettings.hudEnabled = bool(root, "hudEnabled", VisualSettings.hudEnabled);
            VisualSettings.armorHudEnabled = bool(root, "armorHudEnabled", VisualSettings.armorHudEnabled);
            VisualSettings.armorHudX = integer(root, "armorHudX", VisualSettings.armorHudX);
            VisualSettings.armorHudY = integer(root, "armorHudY", VisualSettings.armorHudY);
            VisualSettings.armorHudScale = decimal(root, "armorHudScale", VisualSettings.armorHudScale);
            VisualSettings.armorHudSpacing = integer(root, "armorHudSpacing", VisualSettings.armorHudSpacing);
            VisualSettings.armorHudDurability = bool(root, "armorHudDurability", VisualSettings.armorHudDurability);
            VisualSettings.armorHudDurabilityNumbers = bool(root, "armorHudDurabilityNumbers", VisualSettings.armorHudDurabilityNumbers);
            VisualSettings.armorHudBackground = bool(root, "armorHudBackground", VisualSettings.armorHudBackground);
            VisualSettings.armorHudBackgroundOpacity = decimal(root, "armorHudBackgroundOpacity", VisualSettings.armorHudBackgroundOpacity);
            VisualSettings.armorHudVerticalLayout = bool(root, "armorHudVerticalLayout", VisualSettings.armorHudVerticalLayout);
            VisualSettings.armorHudVerticalNumbersLeft = bool(root, "armorHudVerticalNumbersLeft", VisualSettings.armorHudVerticalNumbersLeft);
            VisualSettings.armorHudHorizontalNumbersAbove = bool(root, "armorHudHorizontalNumbersAbove", VisualSettings.armorHudHorizontalNumbersAbove);
            VisualSettings.armorHudShowItems = bool(root, "armorHudShowItems", VisualSettings.armorHudShowItems);
            VisualSettings.armorHudShowMainHand = bool(root, "armorHudShowMainHand", VisualSettings.armorHudShowMainHand);
            VisualSettings.armorHudShowOffhand = bool(root, "armorHudShowOffhand", VisualSettings.armorHudShowOffhand);
            VisualSettings.armorHudShowArrows = bool(root, "armorHudShowArrows", VisualSettings.armorHudShowArrows);
            VisualSettings.armorHudNormalArrowsEnabled = bool(root, "armorHudNormalArrowsEnabled", VisualSettings.armorHudNormalArrowsEnabled);
            VisualSettings.armorHudSpectralArrowsEnabled = bool(root, "armorHudSpectralArrowsEnabled", VisualSettings.armorHudSpectralArrowsEnabled);
            VisualSettings.armorHudTippedArrowsEnabled = bool(root, "armorHudTippedArrowsEnabled", VisualSettings.armorHudTippedArrowsEnabled);
            VisualSettings.armorHudHideEmptySlots = bool(root, "armorHudHideEmptySlots", VisualSettings.armorHudHideEmptySlots);
            VisualSettings.armorHudAutoColors = bool(root, "armorHudAutoColors", VisualSettings.armorHudAutoColors);
            VisualSettings.armorHudLowWarnings = bool(root, "armorHudLowWarnings", VisualSettings.armorHudLowWarnings);
            VisualSettings.armorHudBarTrack = bool(root, "armorHudBarTrack", VisualSettings.armorHudBarTrack);
            VisualSettings.armorHudVerticalSpacing = integer(root, "armorHudVerticalSpacing", VisualSettings.armorHudVerticalSpacing);
            VisualSettings.armorHudIconSize = integer(root, "armorHudIconSize", VisualSettings.armorHudIconSize);
            VisualSettings.armorHudBarWidth = integer(root, "armorHudBarWidth", VisualSettings.armorHudBarWidth);
            VisualSettings.armorHudBarThickness = integer(root, "armorHudBarThickness", VisualSettings.armorHudBarThickness);
            VisualSettings.armorHudTextScale = decimal(root, "armorHudTextScale", VisualSettings.armorHudTextScale);
            VisualSettings.armorHudTextColor = integer(root, "armorHudTextColor", VisualSettings.armorHudTextColor);
            VisualSettings.armorHudDurabilityColor = integer(root, "armorHudDurabilityColor", VisualSettings.armorHudDurabilityColor);
            VisualSettings.armorHudBackgroundColor = integer(root, "armorHudBackgroundColor", VisualSettings.armorHudBackgroundColor);
            VisualSettings.armorHudHelmetEnabled = bool(root, "armorHudHelmetEnabled", VisualSettings.armorHudHelmetEnabled);
            VisualSettings.armorHudChestEnabled = bool(root, "armorHudChestEnabled", VisualSettings.armorHudChestEnabled);
            VisualSettings.armorHudLeggingsEnabled = bool(root, "armorHudLeggingsEnabled", VisualSettings.armorHudLeggingsEnabled);
            VisualSettings.armorHudBootsEnabled = bool(root, "armorHudBootsEnabled", VisualSettings.armorHudBootsEnabled);
            VisualSettings.armorHudMainHandEnabled = bool(root, "armorHudMainHandEnabled", VisualSettings.armorHudMainHandEnabled);
            VisualSettings.armorHudOffhandEnabled = bool(root, "armorHudOffhandEnabled", VisualSettings.armorHudOffhandEnabled);
            VisualSettings.armorHudIndependentPiecesEnabled = bool(root, "armorHudIndependentPiecesEnabled",
                    VisualSettings.armorHudIndependentPiecesEnabled);
            if (root.has("armorHudPieces") && root.get("armorHudPieces").isJsonObject()) {
                JsonObject savedPieces = root.getAsJsonObject("armorHudPieces");
                for (ArmorHudSlotId id : ArmorHudSlotId.values()) {
                    if (!savedPieces.has(id.configKey()) || !savedPieces.get(id.configKey()).isJsonObject()) continue;
                    JsonObject piece = savedPieces.getAsJsonObject(id.configKey());
                    ArmorHudSlotSettings settings = VisualSettings.armorHudPiece(id);
                    settings.x = integer(piece, "x", settings.x);
                    settings.y = integer(piece, "y", settings.y);
                    settings.scale = decimal(piece, "scale", settings.scale);
                    settings.positionConfigured = bool(piece, "positionConfigured", settings.positionConfigured);
                    settings.horizontalAnchor = enumValue(piece, "horizontalAnchor",
                            HudAnchorMode.class, settings.horizontalAnchor);
                    settings.verticalAnchor = enumValue(piece, "verticalAnchor",
                            HudAnchorMode.class, settings.verticalAnchor);
                    settings.resolvedHorizontalAnchor = enumValue(piece, "resolvedHorizontalAnchor",
                            HudAnchorMode.class, settings.resolvedHorizontalAnchor);
                    settings.resolvedVerticalAnchor = enumValue(piece, "resolvedVerticalAnchor",
                            HudAnchorMode.class, settings.resolvedVerticalAnchor);
                    settings.showDurabilityText = bool(piece, "showDurabilityText", settings.showDurabilityText);
                    settings.showDurabilityBar = bool(piece, "showDurabilityBar", settings.showDurabilityBar);
                    settings.showItemIcon = bool(piece, "showItemIcon", settings.showItemIcon);
                    settings.iconSize = integer(piece, "iconSize", settings.iconSize);
                    settings.textColor = integer(piece, "textColor", settings.textColor);
                    settings.barColor = integer(piece, "barColor", settings.barColor);
                    settings.barWidth = integer(piece, "barWidth", settings.barWidth);
                    settings.barThickness = integer(piece, "barThickness", settings.barThickness);
                    settings.sanitize();
                }
            }
            VisualSettings.scoreboardEnabled = bool(root, "scoreboardEnabled", VisualSettings.scoreboardEnabled);
            VisualSettings.scoreboardScale = decimal(root, "scoreboardScale", VisualSettings.scoreboardScale);
            VisualSettings.scoreboardX = integer(root, "scoreboardX", VisualSettings.scoreboardX);
            VisualSettings.scoreboardY = integer(root, "scoreboardY", VisualSettings.scoreboardY);
            VisualSettings.combineMouseButtonsWithKeystrokes = bool(root, "combineMouseButtonsWithKeystrokes",
                    VisualSettings.combineMouseButtonsWithKeystrokes);
            VisualSettings.inputHudShowW = bool(root, "inputHudShowW", VisualSettings.inputHudShowW);
            VisualSettings.inputHudShowA = bool(root, "inputHudShowA", VisualSettings.inputHudShowA);
            VisualSettings.inputHudShowS = bool(root, "inputHudShowS", VisualSettings.inputHudShowS);
            VisualSettings.inputHudShowD = bool(root, "inputHudShowD", VisualSettings.inputHudShowD);
            VisualSettings.inputHudShowSpace = bool(root, "inputHudShowSpace", VisualSettings.inputHudShowSpace);
            VisualSettings.inputHudShowLmb = bool(root, "inputHudShowLmb", VisualSettings.inputHudShowLmb);
            VisualSettings.inputHudShowRmb = bool(root, "inputHudShowRmb", VisualSettings.inputHudShowRmb);
            VisualSettings.inputHudShowCps = bool(root, "inputHudShowCps", VisualSettings.inputHudShowCps);
            VisualSettings.inputHudShowMouseSensor = bool(root, "inputHudShowMouseSensor", VisualSettings.inputHudShowMouseSensor);
            VisualSettings.inputHudWShape = integer(root, "inputHudWShape", VisualSettings.inputHudWShape);
            VisualSettings.inputHudAShape = integer(root, "inputHudAShape", VisualSettings.inputHudAShape);
            VisualSettings.inputHudSShape = integer(root, "inputHudSShape", VisualSettings.inputHudSShape);
            VisualSettings.inputHudDShape = integer(root, "inputHudDShape", VisualSettings.inputHudDShape);
            VisualSettings.inputHudSpaceShape = integer(root, "inputHudSpaceShape", VisualSettings.inputHudSpaceShape);
            VisualSettings.inputHudLmbShape = integer(root, "inputHudLmbShape", VisualSettings.inputHudLmbShape);
            VisualSettings.inputHudRmbShape = integer(root, "inputHudRmbShape", VisualSettings.inputHudRmbShape);
            VisualSettings.inputHudMouseSensorShape = integer(root, "inputHudMouseSensorShape", VisualSettings.inputHudMouseSensorShape);
            VisualSettings.inputHudMouseDotShape = integer(root, "inputHudMouseDotShape", VisualSettings.inputHudMouseDotShape);
            VisualSettings.inputHudCpsShape = integer(root, "inputHudCpsShape", VisualSettings.inputHudCpsShape);
            VisualSettings.inputHudIdleColor = integer(root, "inputHudIdleColor", VisualSettings.inputHudIdleColor);
            VisualSettings.inputHudPressedColor = integer(root, "inputHudPressedColor", VisualSettings.inputHudPressedColor);
            VisualSettings.mouseTrackerSensitivity = decimal(root, "mouseTrackerSensitivity",
                    VisualSettings.mouseTrackerSensitivity);
            VisualSettings.keystrokesIdleColor = integer(root, "keystrokesIdleColor",
                    VisualSettings.keystrokesIdleColor);
            VisualSettings.keystrokesPressedColor = integer(root, "keystrokesPressedColor",
                    VisualSettings.keystrokesPressedColor);
            VisualSettings.keystrokesUseThemeColor = bool(root, "keystrokesUseThemeColor",
                    VisualSettings.keystrokesUseThemeColor);
            VisualSettings.snaplookEnabled = bool(root, "snaplookEnabled", VisualSettings.snaplookEnabled);
            VisualSettings.snaplookKeyCode = integer(root, "snaplookKeyCode", VisualSettings.snaplookKeyCode);
            VisualSettings.freelookEnabled = bool(root, "freelookEnabled", VisualSettings.freelookEnabled);
            VisualSettings.freelookKeyCode = integer(root, "freelookKeyCode", VisualSettings.freelookKeyCode);
            VisualSettings.freelookToggleKeyCode = integer(root, "freelookToggleKeyCode",
                    VisualSettings.freelookToggleKeyCode);
            VisualSettings.freecamEnabled = bool(root, "freecamEnabled", VisualSettings.freecamEnabled);
            VisualSettings.freecamKeyCode = integer(root, "freecamKeyCode", VisualSettings.freecamKeyCode);
            VisualSettings.freecamMovementKeyCode = integer(root, "freecamMovementKeyCode",
                    VisualSettings.freecamMovementKeyCode);
            VisualSettings.freecamSpeed = decimal(root, "freecamSpeed", VisualSettings.freecamSpeed);
            int[] cameraKeys = { VisualSettings.snaplookKeyCode, VisualSettings.freelookKeyCode,
                    VisualSettings.freelookToggleKeyCode, VisualSettings.freecamKeyCode,
                    VisualSettings.freecamMovementKeyCode };
            boolean duplicateCameraKey = false;
            for (int i = 0; i < cameraKeys.length; i++) {
                for (int j = i + 1; j < cameraKeys.length; j++) {
                    if (cameraKeys[i] == cameraKeys[j]) duplicateCameraKey = true;
                }
            }
            if (duplicateCameraKey) {
                VisualSettings.snaplookKeyCode = 346;
                VisualSettings.freelookKeyCode = 342;
                VisualSettings.freelookToggleKeyCode = 345;
                VisualSettings.freecamKeyCode = 72;
                VisualSettings.freecamMovementKeyCode = 74;
            }
            VisualSettings.fullbrightEnabled = bool(root, "fullbrightEnabled", VisualSettings.fullbrightEnabled);
            VisualSettings.hudBackground = bool(root, "hudBackground", VisualSettings.hudBackground);
            VisualSettings.hudDynamicColor = bool(root, "hudDynamicColor", VisualSettings.hudDynamicColor);
            VisualSettings.hudFade = bool(root, "hudFade", VisualSettings.hudFade);
            VisualSettings.hudShowFps = bool(root, "hudShowFps", VisualSettings.hudShowFps);
            VisualSettings.hudShowCoordinates = bool(root, "hudShowCoordinates", VisualSettings.hudShowCoordinates);
            VisualSettings.hudShowPing = bool(root, "hudShowPing", VisualSettings.hudShowPing);
            VisualSettings.hudShowWorldTime = bool(root, "hudShowWorldTime", VisualSettings.hudShowWorldTime);
            VisualSettings.hudShowBiome = bool(root, "hudShowBiome", VisualSettings.hudShowBiome);
            if (root.has("customHudModules") && root.get("customHudModules").isJsonArray()) {
                CustomHudRegistry.loadFrom(root.getAsJsonArray("customHudModules"));
            } else {
                CustomHudRegistry.loadFrom(null);
            }
            VisualSettings.customCrosshairEnabled = bool(root, "customCrosshairEnabled", VisualSettings.customCrosshairEnabled);
            VisualSettings.crosshairStyle = integer(root, "crosshairStyle", VisualSettings.crosshairStyle);
            VisualSettings.crosshairSize = decimal(root, "crosshairSize", VisualSettings.crosshairSize);
            VisualSettings.crosshairGap = decimal(root, "crosshairGap", VisualSettings.crosshairGap);
            VisualSettings.crosshairThickness = decimal(root, "crosshairThickness", VisualSettings.crosshairThickness);
            VisualSettings.crosshairOpacity = decimal(root, "crosshairOpacity", VisualSettings.crosshairOpacity);
            VisualSettings.crosshairPixelMode = bool(root, "crosshairPixelMode", VisualSettings.crosshairPixelMode);
            VisualSettings.crosshairPixelScale = decimal(root, "crosshairPixelScale", VisualSettings.crosshairPixelScale);
            VisualSettings.crosshairPixelOpacity = decimal(root, "crosshairPixelOpacity", VisualSettings.crosshairPixelOpacity);
            VisualSettings.crosshairPixelBrushColor = integer(root, "crosshairPixelBrushColor", VisualSettings.crosshairPixelBrushColor);
            if (root.has("crosshairPixelColors") && root.get("crosshairPixelColors").isJsonArray()) {
                var savedPixels = root.getAsJsonArray("crosshairPixelColors");
                int[] restoredPixels = new int[256];
                for (int pixel = 0; pixel < Math.min(256, savedPixels.size()); pixel++) {
                    try {
                        restoredPixels[pixel] = savedPixels.get(pixel).getAsInt();
                    } catch (RuntimeException ignored) {
                        restoredPixels[pixel] = 0;
                    }
                }
                VisualSettings.crosshairPixelColors = restoredPixels;
            }
            VisualSettings.hudOpacity = decimal(root, "hudOpacity", VisualSettings.hudOpacity);
            VisualSettings.hudScale = decimal(root, "hudScale", VisualSettings.hudScale);
            VisualSettings.hudX = integer(root, "hudX", VisualSettings.hudX);
            VisualSettings.hudY = integer(root, "hudY", VisualSettings.hudY);

            // Old configs stored one shared origin and scale. Reuse them as migration
            // defaults while spacing the previous stacked lines into separate elements.
            int legacyHudX = VisualSettings.hudX;
            int legacyHudY = VisualSettings.hudY;
            float legacyHudScale = VisualSettings.hudScale;
            VisualSettings.hudFpsX = integer(root, "hudFpsX", legacyHudX);
            VisualSettings.hudFpsY = integer(root, "hudFpsY", legacyHudY);
            VisualSettings.hudFpsScale = decimal(root, "hudFpsScale", legacyHudScale);
            VisualSettings.hudCoordinatesX = integer(root, "hudCoordinatesX", legacyHudX);
            VisualSettings.hudCoordinatesY = integer(root, "hudCoordinatesY", legacyHudY + 20);
            VisualSettings.hudCoordinatesScale = decimal(root, "hudCoordinatesScale", legacyHudScale);
            VisualSettings.hudPingX = integer(root, "hudPingX", legacyHudX);
            VisualSettings.hudPingY = integer(root, "hudPingY", legacyHudY + 40);
            VisualSettings.hudPingScale = decimal(root, "hudPingScale", legacyHudScale);
            VisualSettings.hudWorldTimeX = integer(root, "hudWorldTimeX", legacyHudX);
            VisualSettings.hudWorldTimeY = integer(root, "hudWorldTimeY", legacyHudY + 60);
            VisualSettings.hudWorldTimeScale = decimal(root, "hudWorldTimeScale", legacyHudScale);
            VisualSettings.hudBiomeX = integer(root, "hudBiomeX", legacyHudX);
            VisualSettings.hudBiomeY = integer(root, "hudBiomeY", legacyHudY + 80);
            VisualSettings.hudBiomeScale = decimal(root, "hudBiomeScale", legacyHudScale);

            JsonObject savedHudElements = root.has("hudElements") && root.get("hudElements").isJsonObject()
                    ? root.getAsJsonObject("hudElements") : null;
            for (HudElementId id : HudElementId.values()) {
                HudElementSettings settings = VisualSettings.hudElement(id);
                if (savedHudElements != null && savedHudElements.has(id.configKey())
                        && savedHudElements.get(id.configKey()).isJsonObject()) {
                    JsonObject element = savedHudElements.getAsJsonObject(id.configKey());
                    settings.enabled = bool(element, "enabled", settings.enabled);
                    settings.x = integer(element, "x", settings.x);
                    settings.y = integer(element, "y", settings.y);
                    settings.scale = decimal(element, "scale", settings.scale);
                    settings.opacity = decimal(element, "opacity", settings.opacity);
                    settings.backgroundEnabled = bool(element, "backgroundEnabled", settings.backgroundEnabled);
                    settings.backgroundOpacity = decimal(element, "backgroundOpacity", settings.backgroundOpacity);
                    settings.useThemeColor = bool(element, "useThemeColor", settings.useThemeColor);
                    settings.dynamicColor = bool(element, "dynamicColor", settings.dynamicColor);
                    settings.textColor = integer(element, "textColor", settings.textColor);
                    settings.fade = bool(element, "fade", settings.fade);
                    settings.alignment = integer(element, "alignment", settings.alignment);
                    settings.horizontalAnchor = enumValue(element, "horizontalAnchor",
                            HudAnchorMode.class, settings.horizontalAnchor);
                    settings.verticalAnchor = enumValue(element, "verticalAnchor",
                            HudAnchorMode.class, settings.verticalAnchor);
                    settings.resolvedHorizontalAnchor = enumValue(element, "resolvedHorizontalAnchor",
                            HudAnchorMode.class, settings.resolvedHorizontalAnchor);
                    settings.resolvedVerticalAnchor = enumValue(element, "resolvedVerticalAnchor",
                            HudAnchorMode.class, settings.resolvedVerticalAnchor);
                    settings.anchorSettingsConfigured = bool(element, "anchorSettingsConfigured",
                            settings.anchorSettingsConfigured);
                } else {
                    // Migration from previous versions which stored HUD properties as flat keys.
                    switch (id) {
                        case FPS -> {
                            settings.enabled = bool(root, "hudShowFps", settings.enabled);
                            settings.x = integer(root, "hudFpsX", legacyHudX);
                            settings.y = integer(root, "hudFpsY", legacyHudY);
                            settings.scale = decimal(root, "hudFpsScale", legacyHudScale);
                        }
                        case COORDINATES -> {
                            settings.enabled = bool(root, "hudShowCoordinates", settings.enabled);
                            settings.x = integer(root, "hudCoordinatesX", legacyHudX);
                            settings.y = integer(root, "hudCoordinatesY", legacyHudY + 20);
                            settings.scale = decimal(root, "hudCoordinatesScale", legacyHudScale);
                        }
                        case PING -> {
                            settings.enabled = bool(root, "hudShowPing", settings.enabled);
                            settings.x = integer(root, "hudPingX", legacyHudX);
                            settings.y = integer(root, "hudPingY", legacyHudY + 40);
                            settings.scale = decimal(root, "hudPingScale", legacyHudScale);
                        }
                        case WORLD_TIME -> {
                            settings.enabled = bool(root, "hudShowWorldTime", settings.enabled);
                            settings.x = integer(root, "hudWorldTimeX", legacyHudX);
                            settings.y = integer(root, "hudWorldTimeY", legacyHudY + 60);
                            settings.scale = decimal(root, "hudWorldTimeScale", legacyHudScale);
                        }
                        case BIOME -> {
                            settings.enabled = bool(root, "hudShowBiome", settings.enabled);
                            settings.x = integer(root, "hudBiomeX", legacyHudX);
                            settings.y = integer(root, "hudBiomeY", legacyHudY + 80);
                            settings.scale = decimal(root, "hudBiomeScale", legacyHudScale);
                        }
                    }
                    settings.opacity = VisualSettings.hudOpacity;
                    settings.backgroundEnabled = VisualSettings.hudBackground;
                    settings.backgroundOpacity = 0.72f;
                    settings.useThemeColor = true;
                    settings.dynamicColor = VisualSettings.hudDynamicColor;
                    settings.textColor = VisualSettings.accentColor;
                    settings.fade = VisualSettings.hudFade;
                }
                if (source.equals(FILE) && storedVersion < 19) settings.backgroundEnabled = true;
                settings.sanitize(id);
            }
            if (source.equals(FILE) && storedVersion < 19) VisualSettings.armorHudBackground = true;

            VisualSettings.favoriteHudElements.clear();
            if (root.has("favoriteHudElements") && root.get("favoriteHudElements").isJsonArray()) {
                for (var favorite : root.getAsJsonArray("favoriteHudElements")) {
                    if (!favorite.isJsonPrimitive()) continue;
                    String key = favorite.getAsString();
                    for (HudElementId id : HudElementId.values()) {
                        if (id.configKey().equals(key)) { VisualSettings.favoriteHudElements.add(key); break; }
                    }
                }
            }

            VisualSettings.animationsEnabled = bool(root, "animationsEnabled", VisualSettings.animationsEnabled);
            VisualSettings.reducedMotion = bool(root, "reducedMotion", VisualSettings.reducedMotion);
            VisualSettings.glassBlur = bool(root, "glassBlur", VisualSettings.glassBlur);
            VisualSettings.glassBlurStrength = integer(root, "glassBlurStrength", VisualSettings.glassBlurStrength);
            VisualSettings.motionBlurEnabled = bool(root, "motionBlurEnabled", VisualSettings.motionBlurEnabled);
            VisualSettings.motionBlurStrength = VisualSettings.clamp(
                    decimal(root, "motionBlurStrength", VisualSettings.motionBlurStrength), 0.0f, 0.88f);
            // Existing v0.10 configs opened the tab layout by default. Upgrade those
            // configs to the GTA-style radial navigation once; v12+ keeps the user's choice.
            VisualSettings.gtaInterface = source.equals(FILE) && storedVersion < 12
                    ? true : bool(root, "gtaInterface", VisualSettings.gtaInterface);
            VisualSettings.animationSpeed = decimal(root, "animationSpeed", VisualSettings.animationSpeed);
            VisualSettings.uiSurfaceOpacity = decimal(root, "uiSurfaceOpacity", VisualSettings.uiSurfaceOpacity);
            VisualSettings.uiCornerScale = decimal(root, "uiCornerScale", VisualSettings.uiCornerScale);
            VisualSettings.lightweightUi = bool(root, "lightweightUi", VisualSettings.lightweightUi);
            VisualSettings.connectionEnabled = bool(root, "connectionEnabled", VisualSettings.connectionEnabled);
            VisualSettings.adaptiveRenderDistance = bool(root, "adaptiveRenderDistance", VisualSettings.adaptiveRenderDistance);
            VisualSettings.adaptiveTargetFps = integer(root, "adaptiveTargetFps", VisualSettings.adaptiveTargetFps);
            VisualSettings.adaptiveMinRenderDistance = integer(root, "adaptiveMinRenderDistance", VisualSettings.adaptiveMinRenderDistance);
            VisualSettings.adaptiveMaxRenderDistance = integer(root, "adaptiveMaxRenderDistance", VisualSettings.adaptiveMaxRenderDistance);

            VisualSettings.viewmodelX = decimal(root, "viewmodelX", VisualSettings.viewmodelX);
            VisualSettings.viewmodelY = decimal(root, "viewmodelY", VisualSettings.viewmodelY);
            VisualSettings.viewmodelZ = decimal(root, "viewmodelZ", VisualSettings.viewmodelZ);
            VisualSettings.viewmodelRotationX = decimal(root, "viewmodelRotationX", VisualSettings.viewmodelRotationX);
            VisualSettings.viewmodelRotationY = decimal(root, "viewmodelRotationY", VisualSettings.viewmodelRotationY);
            VisualSettings.viewmodelRotationZ = decimal(root, "viewmodelRotationZ", VisualSettings.viewmodelRotationZ);
            VisualSettings.viewmodelScale = decimal(root, "viewmodelScale", VisualSettings.viewmodelScale);
            VisualSettings.offhandViewmodelX = decimal(root, "offhandViewmodelX", VisualSettings.offhandViewmodelX);
            VisualSettings.offhandViewmodelY = decimal(root, "offhandViewmodelY", VisualSettings.offhandViewmodelY);
            VisualSettings.offhandViewmodelZ = decimal(root, "offhandViewmodelZ", VisualSettings.offhandViewmodelZ);
            VisualSettings.offhandViewmodelRotationX = decimal(root, "offhandViewmodelRotationX", VisualSettings.offhandViewmodelRotationX);
            VisualSettings.offhandViewmodelRotationY = decimal(root, "offhandViewmodelRotationY", VisualSettings.offhandViewmodelRotationY);
            VisualSettings.offhandViewmodelRotationZ = decimal(root, "offhandViewmodelRotationZ", VisualSettings.offhandViewmodelRotationZ);
            VisualSettings.offhandViewmodelScale = decimal(root, "offhandViewmodelScale", VisualSettings.offhandViewmodelScale);
            VisualSettings.swingIntensity = decimal(root, "swingIntensity", VisualSettings.swingIntensity);
            VisualSettings.swingSpeed = decimal(root, "swingSpeed", VisualSettings.swingSpeed);
            VisualSettings.swingDuration = decimal(root, "swingDuration", VisualSettings.swingDuration);
            VisualSettings.swingDepth = decimal(root, "swingDepth", VisualSettings.swingDepth);
            VisualSettings.swingPitch = decimal(root, "swingPitch", VisualSettings.swingPitch);
            VisualSettings.swingSmoothness = decimal(root, "swingSmoothness", VisualSettings.swingSmoothness);
            VisualSettings.swingTransitionSpeed = decimal(root, "swingTransitionSpeed", VisualSettings.swingTransitionSpeed);
            VisualSettings.hitColorEnabled = bool(root, "hitColorEnabled", VisualSettings.hitColorEnabled);
            VisualSettings.hitColor = integer(root, "hitColor", VisualSettings.hitColor);
            VisualSettings.hitColorCoverage = decimal(root, "hitColorCoverage", VisualSettings.hitColorCoverage);
            VisualSettings.hitColorOpacity = decimal(root, "hitColorOpacity", VisualSettings.hitColorOpacity);
            VisualSettings.hitColorIntensity = decimal(root, "hitColorIntensity", VisualSettings.hitColorIntensity);
            VisualSettings.hitColorFadeInMs = integer(root, "hitColorFadeInMs", VisualSettings.hitColorFadeInMs);
            VisualSettings.hitColorDurationMs = integer(root, "hitColorDurationMs", VisualSettings.hitColorDurationMs);
            VisualSettings.hitColorFadeOutMs = integer(root, "hitColorFadeOutMs", VisualSettings.hitColorFadeOutMs);
            VisualSettings.hitColorSmoothTransitions = bool(root, "hitColorSmoothTransitions", VisualSettings.hitColorSmoothTransitions);
            VisualSettings.hitColorBlendMode = integer(root, "hitColorBlendMode", VisualSettings.hitColorBlendMode);
            VisualSettings.sanitize();
        } catch (Exception exception) {
            if (source.equals(FILE)) {
                try {
                    backupCorruptConfig(source);
                } catch (IOException backupFailure) {
                    exception.addSuppressed(backupFailure);
                }
            }
            System.err.println("[Apex] Could not load visual settings from " + source.getFileName()
                    + ": " + exception.getMessage());
        }
    }

    /**
     * Start from the existing object so settings introduced by a newer build or another
     * compatible extension are not silently deleted by an older APEX build.
     */
    private static JsonObject readExistingRootForSave() throws IOException {
        if (!Files.isRegularFile(FILE)) return new JsonObject();
        try {
            return parseConfigObject(FILE);
        } catch (RuntimeException malformed) {
            backupCorruptConfig(FILE);
            return new JsonObject();
        }
    }

    private static JsonObject parseConfigObject(Path source) throws IOException {
        var parsed = JsonParser.parseString(Files.readString(source, StandardCharsets.UTF_8));
        if (!parsed.isJsonObject()) {
            throw new IllegalStateException("Configuration root must be a JSON object.");
        }
        return parsed.getAsJsonObject();
    }

    private static void writeAtomically(Path target, String contents) throws IOException {
        Path temporary = target.resolveSibling(target.getFileName() + ".tmp");
        try {
            Files.writeString(temporary, contents, StandardCharsets.UTF_8);
            try {
                Files.move(temporary, target, StandardCopyOption.ATOMIC_MOVE,
                        StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException unsupported) {
                Files.move(temporary, target, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(temporary);
        }
    }

    private static void backupBeforeMigration(Path source, int version) throws IOException {
        Path backup = source.resolveSibling(source.getFileName() + ".v" + version + ".bak");
        if (!Files.exists(backup)) Files.copy(source, backup);
    }

    private static void backupCorruptConfig(Path source) throws IOException {
        if (!Files.isRegularFile(source)) return;
        Path backup = source.resolveSibling(source.getFileName() + ".corrupt.bak");
        if (Files.exists(backup)) {
            backup = source.resolveSibling(source.getFileName() + ".corrupt-" + System.currentTimeMillis() + ".bak");
        }
        Files.copy(source, backup);
    }

    private static boolean bool(JsonObject root, String key, boolean fallback) {
        return root.has(key) && !root.get(key).isJsonNull() ? root.get(key).getAsBoolean() : fallback;
    }

    private static int integer(JsonObject root, String key, int fallback) {
        return root.has(key) && !root.get(key).isJsonNull() ? root.get(key).getAsInt() : fallback;
    }

    private static float decimal(JsonObject root, String key, float fallback) {
        return root.has(key) && !root.get(key).isJsonNull() ? root.get(key).getAsFloat() : fallback;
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