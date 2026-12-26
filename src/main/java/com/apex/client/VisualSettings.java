package com.apex.client;

import com.apex.client.gui.ApexClassicTheme;

import java.util.EnumMap;
import java.util.LinkedHashSet;
import java.util.Set;

public final class VisualSettings {
    public static final String[] MATERIAL_NAMES = {
            "Petal", "Midnight", "Crimson Edge", "Teal Glass", "Blue Glass",
            "Porcelain", "Slate", "Slate", "Elevation",
            "Slate", "Northern Glow", "Slate", "Frosted Mist"
    };

    private static final int[] THEME_ACCENTS = {
            0xFFE45C9B, 0xFF9C82B7, 0xFFE33B49, 0xFF43D8D0, 0xFF78A9FF,
            0xFF657FBA, 0xFFB58F59, 0xFF38A6E8, 0xFF8C9EFF,
            0xFFFF8FA3, 0xFF6CE6B5, 0xFF77E5F2, 0xFF4F8CAC
    };
    private static final int[] THEME_SECONDARIES = {
            0xFFFF91C2, 0xFFC5ACD9, 0xFFFF6872, 0xFF9AF8EB, 0xFFB7D3FF,
            0xFF8BA5DB, 0xFFD9C397, 0xFF79CEFF, 0xFFB7C3FF,
            0xFFFFB7C2, 0xFFB4F6D6, 0xFFFFA9E7, 0xFF79B9D9
    };

    public static int themeIndex = 0;
    public static int accentColor = THEME_ACCENTS[0];
    public static int secondaryColor = THEME_SECONDARIES[0];

    // Unified color language shared by every Apex HUD element.
    public static boolean neonHudEnabled = true;
    public static boolean neonHudDynamic = true;
    public static boolean neonHudBackgrounds = false;
    public static float neonHudGlow = 0.68f;
    public static int crosshairColor = 0xFFE50914;

    // Optional client-side cinematic camera treatment.
    public static boolean cinematicSmoothingEnabled = false;
    public static float cinematicSmoothing = 0.35f;
    public static boolean cinematicFovEnabled = false;
    public static float cinematicFov = 90.0f;

    // Hold-to-zoom camera FOV effect; strength is a multiplier rather than a renderer scale.
    public static boolean zoomEnabled = true;
    public static float zoomStrength = 4.0f;
    public static boolean zoomSmooth = true;
    /** Remaining mouse-look sensitivity at maximum zoom (0.35 = 35%). */
    public static float zoomSensitivity = 0.35f;

    // Optional crystal cleanup prediction; always disabled when a compatible server opts out.
    public static boolean crystalOptimizerEnabled = true;
    public static boolean crystalOptimizerKeepRender = false;

    // AppleSkin-style food information, rendered with Minecraft's resource-pack GUI sprites.
    public static boolean foodHudEnabled = true;
    public static boolean foodHudShowFoodPreview = true;
    public static boolean foodHudShowSaturation = true;
    /** Opaque RGB tint applied to every food HUD preview sprite. */
    public static int foodHudColor = 0xFFFFFFFF;

    public static boolean hudEnabled = true;
    public static boolean armorHudEnabled = true;
    /** Negative X keeps the armor HUD centered until the user repositions it. */
    public static int armorHudX = -1;
    public static int armorHudY = 8;
    public static float armorHudScale = 1.0f;
    public static int armorHudSpacing = 2;
    public static boolean armorHudDurability = true;
    public static boolean armorHudDurabilityNumbers = true;
    public static boolean armorHudBackground = true;
    public static float armorHudBackgroundOpacity = 0.44f;
    public static boolean armorHudVerticalLayout = true;
    public static boolean armorHudVerticalNumbersLeft = true;
    public static boolean armorHudHorizontalNumbersAbove = true;
    public static boolean armorHudShowItems = true;
    public static boolean armorHudShowMainHand = true;
    public static boolean armorHudShowOffhand = false;
    public static boolean armorHudShowArrows = false;
    public static boolean armorHudNormalArrowsEnabled = true;
    public static boolean armorHudSpectralArrowsEnabled = true;
    public static boolean armorHudTippedArrowsEnabled = true;
    public static boolean armorHudHideEmptySlots = true;
    public static boolean armorHudAutoColors = true;
    public static boolean armorHudLowWarnings = true;
    public static boolean armorHudBarTrack = true;
    public static int armorHudVerticalSpacing = 3;
    public static int armorHudIconSize = 16;
    public static int armorHudBarWidth = 16;
    public static int armorHudBarThickness = 2;
    public static float armorHudTextScale = 1.0f;
    public static int armorHudTextColor = 0xFFFFFFFF;
    public static int armorHudDurabilityColor = 0xFF55D98A;
    public static int armorHudBackgroundColor = 0xAA101724;
    public static boolean armorHudHelmetEnabled = true;
    public static boolean armorHudChestEnabled = true;
    public static boolean armorHudLeggingsEnabled = true;
    public static boolean armorHudBootsEnabled = true;
    public static boolean armorHudMainHandEnabled = true;
    public static boolean armorHudOffhandEnabled = false;
    public static boolean armorHudIndependentPiecesEnabled = false;
    public static final EnumMap<ArmorHudSlotId, ArmorHudSlotSettings> ARMOR_HUD_PIECES =
            new EnumMap<>(ArmorHudSlotId.class);

    static {
        for (ArmorHudSlotId id : ArmorHudSlotId.values()) {
            ARMOR_HUD_PIECES.put(id, new ArmorHudSlotSettings());
        }
    }

    public static ArmorHudSlotSettings armorHudPiece(ArmorHudSlotId id) {
        return ARMOR_HUD_PIECES.get(id);
    }
    /** Scale and screen-space offsets for the live vanilla sidebar. */
    public static boolean scoreboardEnabled = true;
    public static float scoreboardScale = 1.0f;
    public static int scoreboardX = 0;
    public static int scoreboardY = 0;
    /** Keep mouse indicators independent in config while optionally combining them with keys. */
    public static boolean combineMouseButtonsWithKeystrokes = true;
    public static boolean inputHudShowW = true;
    public static boolean inputHudShowA = true;
    public static boolean inputHudShowS = true;
    public static boolean inputHudShowD = true;
    public static boolean inputHudShowSpace = true;
    public static boolean inputHudShowLmb = true;
    public static boolean inputHudShowRmb = true;
    public static boolean inputHudShowCps = true;
    public static boolean inputHudShowMouseSensor = true;

    // Shape styles are independent per visible Input HUD component:
    // 0 classic, 1 square, 2 soft square, 3 capsule, 4 outline.
    public static int inputHudWShape = 0;
    public static int inputHudAShape = 0;
    public static int inputHudSShape = 0;
    public static int inputHudDShape = 0;
    public static int inputHudSpaceShape = 0;
    public static int inputHudLmbShape = 0;
    public static int inputHudRmbShape = 0;
    public static int inputHudMouseSensorShape = 0;
    public static int inputHudMouseDotShape = 0;
    public static int inputHudCpsShape = 0;

    public static int inputHudIdleColor = 0xFF101810;
    public static int inputHudPressedColor = 0xFF22C55E;
    public static float mouseTrackerSensitivity = 1.0f;
    public static int keystrokesIdleColor = 0xFF4B535F;
    public static int keystrokesPressedColor = 0xFF22C55E;
    public static boolean keystrokesUseThemeColor = false;
    public static boolean snaplookEnabled = true;
    /** GLFW key code; Right Alt by default. */
    public static int snaplookKeyCode = 346;
    public static boolean freelookEnabled = true;
    /** GLFW key code; Left Alt by default. */
    public static int freelookKeyCode = 342;
    /** Separate key that latches Freelook until pressed a second time; Right Control by default. */
    public static int freelookToggleKeyCode = 345;
    /** Client-side independent free-flight camera. */
    public static boolean freecamEnabled = true;
    /** GLFW key code; H toggles Freecam by default. */
    public static int freecamKeyCode = 72;
    /** GLFW key code; J switches between camera and player movement. */
    public static int freecamMovementKeyCode = 74;
    /** Freecam movement speed, in blocks per second. */
    public static float freecamSpeed = 10.0f;
    public static boolean fullbrightEnabled = false;
    /** Search recent chat messages from the current client session. */
    public static boolean chatSearchEnabled = false;
    /** Increase vanilla chat display and sent-message history to 500 entries. */
    public static boolean chatHistoryEnabled = false;
    public static boolean hudBackground = false;
    public static boolean hudDynamicColor = true;
    public static boolean hudFade = true;
    public static boolean hudShowFps = true;
    public static boolean hudShowCoordinates = true;
    public static boolean hudShowPing = true;
    public static boolean hudShowWorldTime = false;
    public static boolean hudShowBiome = false;
    public static boolean customCrosshairEnabled = false;
    public static int crosshairStyle = 1;
    public static float crosshairSize = 7.0f;
    public static float crosshairGap = 2.0f;
    public static float crosshairThickness = 2.0f;
    public static float crosshairOpacity = 1.0f;
    public static boolean crosshairPixelMode = false;
    public static float crosshairPixelScale = 2.0f;
    public static float crosshairPixelOpacity = 1.0f;
    public static int crosshairPixelBrushColor = 0xFFFFFFFF;
    public static int[] crosshairPixelColors = createDefaultCrosshairPixels();
    public static float hudOpacity = 0.72f;
    /** Legacy aggregate coordinates retained for migration of older configurations. */
    public static float hudScale = 1.0f;
    public static int hudX = 14;
    public static int hudY = 14;

    public static int hudFpsX = 14;
    public static int hudFpsY = 14;
    public static float hudFpsScale = 1.0f;
    public static int hudCoordinatesX = 14;
    public static int hudCoordinatesY = 34;
    public static float hudCoordinatesScale = 1.0f;
    public static int hudPingX = 14;
    public static int hudPingY = 54;
    public static float hudPingScale = 1.0f;
    public static int hudWorldTimeX = 14;
    public static int hudWorldTimeY = 74;
    public static float hudWorldTimeScale = 1.0f;
    public static int hudBiomeX = 14;
    public static int hudBiomeY = 94;
    public static float hudBiomeScale = 1.0f;

    public static boolean animationsEnabled = true;
    public static boolean reducedMotion = false;
    public static boolean glassBlur = true;
    /** 0 = no blur, 100 = maximum vanilla menu background blur. */
    public static int glassBlurStrength = 50;
    /** Temporal world-frame accumulation is opt-in because it adds a full-screen post pass. */
    public static boolean motionBlurEnabled = false;
    /** Previous-frame contribution; clamped to 0.0–0.88 by the renderer. */
    public static float motionBlurStrength = 0.38f;
    /** The radial GTA-style inventory navigation is the default APEX interface. */
    public static boolean gtaInterface = true;
    public static float animationSpeed = 1.0f;
    /** APEX interface surface opacity, applied by the shared GUI primitives. */
    public static float uiSurfaceOpacity = 0.88f;
    /** Multiplier for rounded GUI corners; 1.0 preserves each material default. */
    public static float uiCornerScale = 1.0f;
    /** Skips decorative shadows and reduces costly animated surface details. */
    public static boolean lightweightUi = false;

    /** Opt-in, read-only Sodium/VulkanMod compatibility diagnostics. */
    public static boolean connectionEnabled = false;
    public static boolean adaptiveRenderDistance = false;
    public static int adaptiveTargetFps = 120;
    public static int adaptiveMinRenderDistance = 4;
    public static int adaptiveMaxRenderDistance = 16;

    public static float viewmodelX = 0.0f;
    public static float viewmodelY = 0.0f;
    public static float viewmodelZ = 0.0f;
    public static float viewmodelRotationX = 0.0f;
    public static float viewmodelRotationY = 0.0f;
    public static float viewmodelRotationZ = 0.0f;
    public static float viewmodelScale = 1.0f;
    /** Original swing defaults preserve the existing compact forward/back animation. */
    public static float swingIntensity = 0.75f;
    public static float swingSpeed = 1.0f;
    public static float swingDuration = 1.0f;
    public static float swingDepth = 0.115f;
    public static float swingPitch = 7.5f;
    public static float swingSmoothness = 1.0f;
    public static float swingTransitionSpeed = 1.0f;

    /** Entity hurt tint is a local rendering effect only; it does not alter damage or hitboxes. */
    public static boolean hitColorEnabled = false;
    public static int hitColor = 0xFF4FB8FF;
    public static float hitColorCoverage = 100.0f;
    public static float hitColorOpacity = 80.0f;
    public static float hitColorIntensity = 85.0f;
    public static int hitColorFadeInMs = 40;
    public static int hitColorDurationMs = 120;
    public static int hitColorFadeOutMs = 180;
    public static boolean hitColorSmoothTransitions = true;
    /** 0 = tint blend, 1 = additive color shift, 2 = multiply. */
    public static int hitColorBlendMode = 0;

    /** Transient editor state. This flag is not written to configuration. */
    public static boolean viewmodelEditorActive = false;
    public static boolean hudEditorActive = false;

    public static final EnumMap<HudElementId, HudElementSettings> HUD_ELEMENTS =
            new EnumMap<>(HudElementId.class);
    /** 0 = white module glyphs, 1 = gray module glyphs. */
    public static int moduleIconColorMode = 0;
    /** Persistent favorites used by HUD Studio's module browser. */
    public static final Set<String> favoriteHudElements = new LinkedHashSet<>();

    static {
        for (HudElementId id : HudElementId.values()) {
            HUD_ELEMENTS.put(id, new HudElementSettings(id));
        }
    }

    public static HudElementSettings hudElement(HudElementId id) {
        return HUD_ELEMENTS.get(id);
    }

    public static void resetArmorHud() {
        armorHudEnabled = true;
        armorHudX = -1;
        armorHudY = 8;
        armorHudScale = 1.0f;
        armorHudSpacing = 2;
        armorHudDurability = true;
        armorHudDurabilityNumbers = true;
        armorHudBackground = true;
        armorHudBackgroundOpacity = 0.44f;
        armorHudVerticalLayout = true;
        armorHudVerticalNumbersLeft = true;
        armorHudHorizontalNumbersAbove = true;
        armorHudShowItems = true;
        armorHudShowMainHand = true;
        armorHudShowOffhand = false;
        armorHudShowArrows = false;
        armorHudNormalArrowsEnabled = true;
        armorHudSpectralArrowsEnabled = true;
        armorHudTippedArrowsEnabled = true;
        armorHudHideEmptySlots = true;
        armorHudAutoColors = true;
        armorHudLowWarnings = true;
        armorHudBarTrack = true;
        armorHudVerticalSpacing = 3;
        armorHudIconSize = 16;
        armorHudBarWidth = 16;
        armorHudBarThickness = 2;
        armorHudTextScale = 1.0f;
        armorHudTextColor = 0xFFFFFFFF;
        armorHudDurabilityColor = 0xFF55D98A;
        armorHudBackgroundColor = 0xAA101724;
        armorHudHelmetEnabled = true;
        armorHudChestEnabled = true;
        armorHudLeggingsEnabled = true;
        armorHudBootsEnabled = true;
        armorHudMainHandEnabled = true;
        armorHudOffhandEnabled = false;
        armorHudIndependentPiecesEnabled = false;
        for (ArmorHudSlotSettings settings : ARMOR_HUD_PIECES.values()) settings.reset();
    }

    public static void resetCrosshairPixels() {
        crosshairPixelMode = true;
        crosshairPixelScale = 2.0f;
        crosshairPixelOpacity = 1.0f;
        crosshairPixelBrushColor = 0xFFFFFFFF;
        crosshairPixelColors = createDefaultCrosshairPixels();
        customCrosshairEnabled = true;
    }

    private static int[] createDefaultCrosshairPixels() {
        int[] pixels = new int[16 * 16];
        int white = 0xFFFFFFFF;
        for (int i = 3; i <= 12; i++) {
            pixels[7 * 16 + i] = white;
            pixels[8 * 16 + i] = white;
            pixels[i * 16 + 7] = white;
            pixels[i * 16 + 8] = white;
        }
        return pixels;
    }

    public static void resetHitColor() {
        hitColorEnabled = false;
        hitColor = 0xFF4FB8FF;
        hitColorCoverage = 100.0f;
        hitColorOpacity = 80.0f;
        hitColorIntensity = 85.0f;
        hitColorFadeInMs = 40;
        hitColorDurationMs = 120;
        hitColorFadeOutMs = 180;
        hitColorSmoothTransitions = true;
        hitColorBlendMode = 0;
    }

    public static void resetHitSwingAnimation() {
        swingIntensity = 0.75f;
        swingSpeed = 1.0f;
        swingDuration = 1.0f;
        swingDepth = 0.115f;
        swingPitch = 7.5f;
        swingSmoothness = 1.0f;
        swingTransitionSpeed = 1.0f;
    }

    public static void resetHudElements() {
        for (HudElementId id : HudElementId.values()) {
            HUD_ELEMENTS.put(id, new HudElementSettings(id));
        }
    }
    public static float offhandViewmodelX = 0.0f;
    public static float offhandViewmodelY = 0.0f;
    public static float offhandViewmodelZ = 0.0f;
    public static float offhandViewmodelRotationX = 0.0f;
    public static float offhandViewmodelRotationY = 0.0f;
    public static float offhandViewmodelRotationZ = 0.0f;
    public static float offhandViewmodelScale = 1.0f;

    private VisualSettings() {}

    /** Select one of the ten currently available presets; retired palette slots remain for config compatibility. */
    public static void setTheme(int index) {
        themeIndex = ApexClassicTheme.normalizeSelectableIndex(index);
        accentColor = THEME_ACCENTS[themeIndex] | 0xFF000000;
        secondaryColor = THEME_SECONDARIES[themeIndex] | 0xFF000000;
    }

    private static int clampShape(int shape) {
        return Math.max(0, Math.min(4, shape));
    }

    public static void sanitize() {
        themeIndex = ApexClassicTheme.normalizeSelectableIndex(themeIndex);
        accentColor |= 0xFF000000;
        secondaryColor |= 0xFF000000;
        crosshairColor |= 0xFF000000;
        neonHudGlow = clamp(neonHudGlow, 0.0f, 1.0f);
        cinematicSmoothing = clamp(cinematicSmoothing, 0.05f, 1.0f);
        cinematicFov = clamp(cinematicFov, 70.0f, 110.0f);
        zoomStrength = clamp(zoomStrength, 2.0f, 12.0f);
        zoomSensitivity = clamp(zoomSensitivity, 0.10f, 1.0f);
        inputHudWShape = clampShape(inputHudWShape);
        inputHudAShape = clampShape(inputHudAShape);
        inputHudSShape = clampShape(inputHudSShape);
        inputHudDShape = clampShape(inputHudDShape);
        inputHudSpaceShape = clampShape(inputHudSpaceShape);
        inputHudLmbShape = clampShape(inputHudLmbShape);
        inputHudRmbShape = clampShape(inputHudRmbShape);
        inputHudMouseSensorShape = clampShape(inputHudMouseSensorShape);
        inputHudMouseDotShape = clampShape(inputHudMouseDotShape);
        inputHudCpsShape = clampShape(inputHudCpsShape);
        inputHudIdleColor |= 0xFF000000;
        inputHudPressedColor |= 0xFF000000;
        hudOpacity = clamp(hudOpacity, 0.0f, 1.0f);
        armorHudX = Math.max(-1, Math.min(10000, armorHudX));
        armorHudY = Math.max(0, Math.min(10000, armorHudY));
        armorHudScale = clamp(armorHudScale, 0.5f, 2.0f);
        armorHudSpacing = Math.max(0, Math.min(12, armorHudSpacing));
        armorHudBackgroundOpacity = clamp(armorHudBackgroundOpacity, 0.0f, 1.0f);
        armorHudVerticalSpacing = Math.max(0, Math.min(16, armorHudVerticalSpacing));
        armorHudIconSize = Math.max(12, Math.min(24, armorHudIconSize));
        armorHudBarWidth = Math.max(6, Math.min(32, armorHudBarWidth));
        armorHudBarThickness = Math.max(1, Math.min(5, armorHudBarThickness));
        armorHudTextScale = clamp(armorHudTextScale, 0.6f, 1.8f);
        armorHudTextColor |= 0xFF000000;
        armorHudDurabilityColor |= 0xFF000000;
        armorHudBackgroundColor = ((Math.round(armorHudBackgroundOpacity * 255.0f) << 24)
                | (armorHudBackgroundColor & 0x00FFFFFF));
        scoreboardScale = clamp(scoreboardScale, 0.5f, 2.0f);
        scoreboardX = Math.max(-10000, Math.min(10000, scoreboardX));
        scoreboardY = Math.max(-10000, Math.min(10000, scoreboardY));
        mouseTrackerSensitivity = clamp(mouseTrackerSensitivity, 0.0f, 2.5f);
        keystrokesIdleColor |= 0xFF000000;
        keystrokesPressedColor |= 0xFF000000;
        for (ArmorHudSlotSettings settings : ARMOR_HUD_PIECES.values()) settings.sanitize();
        hudScale = clamp(hudScale, 0.5f, 2.5f);
        hudX = Math.max(0, Math.min(10000, hudX));
        hudY = Math.max(0, Math.min(10000, hudY));
        hudFpsX = Math.max(0, Math.min(10000, hudFpsX));
        hudFpsY = Math.max(0, Math.min(10000, hudFpsY));
        hudFpsScale = clamp(hudFpsScale, 0.5f, 2.5f);
        hudCoordinatesX = Math.max(0, Math.min(10000, hudCoordinatesX));
        hudCoordinatesY = Math.max(0, Math.min(10000, hudCoordinatesY));
        hudCoordinatesScale = clamp(hudCoordinatesScale, 0.5f, 2.5f);
        hudPingX = Math.max(0, Math.min(10000, hudPingX));
        hudPingY = Math.max(0, Math.min(10000, hudPingY));
        hudPingScale = clamp(hudPingScale, 0.5f, 2.5f);
        hudWorldTimeX = Math.max(0, Math.min(10000, hudWorldTimeX));
        hudWorldTimeY = Math.max(0, Math.min(10000, hudWorldTimeY));
        hudWorldTimeScale = clamp(hudWorldTimeScale, 0.5f, 2.5f);
        hudBiomeX = Math.max(0, Math.min(10000, hudBiomeX));
        hudBiomeY = Math.max(0, Math.min(10000, hudBiomeY));
        hudBiomeScale = clamp(hudBiomeScale, 0.5f, 2.5f);
        for (HudElementId id : HudElementId.values()) HUD_ELEMENTS.get(id).sanitize(id);
        crosshairStyle = Math.max(0, Math.min(3, crosshairStyle));
        crosshairSize = clamp(crosshairSize, 3.0f, 14.0f);
        crosshairGap = clamp(crosshairGap, 0.0f, 8.0f);
        crosshairThickness = clamp(crosshairThickness, 1.0f, 4.0f);
        crosshairOpacity = clamp(crosshairOpacity, 0.10f, 1.0f);
        crosshairPixelScale = clamp(crosshairPixelScale, 1.0f, 6.0f);
        crosshairPixelOpacity = clamp(crosshairPixelOpacity, 0.0f, 1.0f);
        crosshairPixelBrushColor |= 0xFF000000;
        if (crosshairPixelColors == null || crosshairPixelColors.length != 256) {
            int[] repaired = createDefaultCrosshairPixels();
            if (crosshairPixelColors != null) {
                System.arraycopy(crosshairPixelColors, 0, repaired, 0,
                        Math.min(crosshairPixelColors.length, repaired.length));
            }
            crosshairPixelColors = repaired;
        }
        glassBlurStrength = Math.max(0, Math.min(100, glassBlurStrength));
        motionBlurStrength = clamp(motionBlurStrength, 0.0f, 0.88f);
        freecamSpeed = clamp(freecamSpeed, 0.5f, 30.0f);
        animationSpeed = clamp(animationSpeed, 0.15f, 2.5f);
        uiSurfaceOpacity = clamp(uiSurfaceOpacity, 0.35f, 1.0f);
        uiCornerScale = clamp(uiCornerScale, 0.50f, 1.50f);
        adaptiveTargetFps = Math.max(30, Math.min(360, adaptiveTargetFps));
        adaptiveMinRenderDistance = Math.max(2, Math.min(32, adaptiveMinRenderDistance));
        adaptiveMaxRenderDistance = Math.max(adaptiveMinRenderDistance,
                Math.min(32, adaptiveMaxRenderDistance));
        viewmodelX = clamp(viewmodelX, -0.5f, 0.5f);
        viewmodelY = clamp(viewmodelY, -0.5f, 0.5f);
        viewmodelZ = clamp(viewmodelZ, -0.5f, 0.5f);
        viewmodelRotationX = clamp(viewmodelRotationX, -45.0f, 45.0f);
        viewmodelRotationY = clamp(viewmodelRotationY, -45.0f, 45.0f);
        viewmodelRotationZ = clamp(viewmodelRotationZ, -45.0f, 45.0f);
        viewmodelScale = clamp(viewmodelScale, 0.5f, 1.6f);
        offhandViewmodelX = clamp(offhandViewmodelX, -0.5f, 0.5f);
        offhandViewmodelY = clamp(offhandViewmodelY, -0.5f, 0.5f);
        offhandViewmodelZ = clamp(offhandViewmodelZ, -0.5f, 0.5f);
        offhandViewmodelRotationX = clamp(offhandViewmodelRotationX, -45.0f, 45.0f);
        offhandViewmodelRotationY = clamp(offhandViewmodelRotationY, -45.0f, 45.0f);
        offhandViewmodelRotationZ = clamp(offhandViewmodelRotationZ, -45.0f, 45.0f);
        offhandViewmodelScale = clamp(offhandViewmodelScale, 0.5f, 1.6f);
        swingIntensity = clamp(swingIntensity, 0.0f, 1.5f);
        swingSpeed = clamp(swingSpeed, 0.25f, 2.5f);
        swingDuration = clamp(swingDuration, 0.25f, 2.0f);
        swingDepth = clamp(swingDepth, 0.0f, 0.35f);
        swingPitch = clamp(swingPitch, 0.0f, 25.0f);
        swingSmoothness = clamp(swingSmoothness, 0.0f, 1.0f);
        swingTransitionSpeed = clamp(swingTransitionSpeed, 0.25f, 2.5f);
        hitColor |= 0xFF000000;
        hitColorCoverage = clamp(hitColorCoverage, 0.0f, 100.0f);
        hitColorOpacity = clamp(hitColorOpacity, 0.0f, 100.0f);
        hitColorIntensity = clamp(hitColorIntensity, 0.0f, 100.0f);
        hitColorFadeInMs = Math.max(0, Math.min(1000, hitColorFadeInMs));
        hitColorDurationMs = Math.max(0, Math.min(3000, hitColorDurationMs));
        hitColorFadeOutMs = Math.max(0, Math.min(2000, hitColorFadeOutMs));
        hitColorBlendMode = Math.max(0, Math.min(2, hitColorBlendMode));
    }

    public static float clamp(float value, float min, float max) {
        return Math.max(min, Math.min(max, value));
    }
}