package com.apex.client;

import java.util.EnumMap;

public final class VisualSettings {
    /** Legacy theme index retained only so existing JSON files remain readable. */
    public static int themeIndex = 3;
    public static int accentColor = 0xFF8BE9FF;
    public static int secondaryColor = 0xFFB9A4FF;

    // One Soft Neumorphic style with live customization, not a theme collection.
    /** 0 = Soft Light, 1 = Soft Dark, 2 = Custom HSL surface. */
    public static int surfaceTone = 1;
    public static float surfaceHue = 214.0f;
    /** HSL lightness, normalized 0..1. */
    public static float surfaceLightness = 0.20f;
    /** 0 = sharp, 1 = soft, 2 = pill. */
    public static int cornerRadiusMode = 1;
    public static float shadowDepth = 0.75f;
    /** 0 = small, 1 = medium, 2 = large. */
    public static int textSizeMode = 1;
    /** 0 = compact, 1 = comfortable, 2 = roomy. */
    public static int uiDensity = 1;
    public static boolean uiScaleAuto = true;
    public static float uiScale = 1.0f;

    public static boolean hudEnabled = true;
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

    // Freelook is entirely client-side. Existing feature keybinds are not changed.
    public static boolean freelookEnabled = true;
    public static boolean freelookToggleMode = false;
    public static float freelookSensitivity = 1.0f;
    public static boolean freelookInvertY = false;
    /** 0 = off, 1 = fast, 2 = smooth. */
    public static int freelookReturnSmoothing = 2;
    public static boolean freelookStayThirdPerson = false;
    /** Decorative aura around the local player only. */
    public static boolean selfAuraEnabled = false;
    public static float selfAuraIntensity = 0.65f;
    /** Real-time aura animation multiplier; 0.5..3.0, default 1.5. */
    public static float auraAnimationSpeed = 1.5f;
    /** 0 = Rings, 1 = Gold Redemption, 2 = Dark Celestia, 3 = SoundPhile Heaven. */
    public static int selfAuraStyle = 0;
    /** Legacy global interface animation speed, retained for old config compatibility. */
    public static float animationSpeed = 1.0f;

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
    public static float swingIntensity = 0.75f;

    /** Transient editor state. This flag is not written to configuration. */
    public static boolean viewmodelEditorActive = false;
    public static boolean hudEditorActive = false;

    public static final EnumMap<HudElementId, HudElementSettings> HUD_ELEMENTS =
            new EnumMap<>(HudElementId.class);

    static {
        for (HudElementId id : HudElementId.values()) {
            HUD_ELEMENTS.put(id, new HudElementSettings(id));
        }
    }

    public static HudElementSettings hudElement(HudElementId id) {
        return HUD_ELEMENTS.get(id);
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

    /** Legacy API retained for preset migrations; all old theme selections map to Soft. */
    public static void setTheme(int index) {
        themeIndex = 3;
    }

    public static void sanitize() {
        // Any saved legacy theme index migrates to the single Soft UI style.
        themeIndex = 3;
        surfaceTone = Math.max(0, Math.min(2, surfaceTone));
        surfaceHue = ((surfaceHue % 360.0f) + 360.0f) % 360.0f;
        surfaceLightness = clamp(surfaceLightness, 0.10f, 0.90f);
        cornerRadiusMode = Math.max(0, Math.min(2, cornerRadiusMode));
        shadowDepth = clamp(shadowDepth, 0.0f, 1.0f);
        textSizeMode = Math.max(0, Math.min(2, textSizeMode));
        uiDensity = Math.max(0, Math.min(2, uiDensity));
        uiScale = clamp(uiScale, 0.75f, 1.50f);
        freelookSensitivity = clamp(freelookSensitivity, 0.25f, 2.0f);
        freelookReturnSmoothing = Math.max(0, Math.min(2, freelookReturnSmoothing));
        accentColor |= 0xFF000000;
        secondaryColor |= 0xFF000000;
        hudOpacity = clamp(hudOpacity, 0.0f, 1.0f);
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
        for (HudElementSettings settings : HUD_ELEMENTS.values()) {
            settings.sanitize();
        }
        crosshairStyle = Math.max(0, Math.min(3, crosshairStyle));
        crosshairSize = clamp(crosshairSize, 3.0f, 14.0f);
        crosshairGap = clamp(crosshairGap, 0.0f, 8.0f);
        crosshairThickness = clamp(crosshairThickness, 1.0f, 4.0f);
        crosshairOpacity = clamp(crosshairOpacity, 0.10f, 1.0f);
        selfAuraIntensity = clamp(selfAuraIntensity, 0.0f, 1.0f);
        auraAnimationSpeed = clamp(auraAnimationSpeed, 0.5f, 3.0f);
        selfAuraStyle = Math.max(0, Math.min(ApexAuraStyle.count() - 1, selfAuraStyle));
        animationSpeed = clamp(animationSpeed, 0.15f, 2.5f);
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
    }

    public static float clamp(float value, float min, float max) {
        return Math.max(min, Math.min(max, value));
    }
}