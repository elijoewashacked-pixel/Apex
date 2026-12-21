package com.apex.client.gui;

import com.apex.client.VisualSettings;

/**
 * Cached design tokens for the one Soft Neumorphic style.
 *
 * Legacy theme entry points remain as compatibility shims for editor widgets and
 * old config migration. They all resolve to this same style; there is no theme list.
 */
public record ApexTheme(
        int surfaceColor, int surfaceAlpha, int blur,
        int hazeColor, int hazeAlpha,
        int borderColor, int borderWidth, int cornerRadius,
        int specularColor, int specularAlpha,
        int innerShadowColor, int innerShadowAlpha,
        int outerShadowColor, int outerShadowAlpha,
        int textPrimary, int textSecondary, int textMuted,
        int hoverFill, int pressedFill, int selectedFill,
        int toggleOn, int toggleOff,
        int sliderTrack, int sliderFill, int sliderKnob,
        int elevation, int gradientStart, int gradientEnd,
        int radialIdle, int radialSelected
) {
    private static final float BASE_HUE = 218.0f;
    private static ApexTheme cached;
    private static int cachedSignature = Integer.MIN_VALUE;

    /** Returns the one active Soft style, recalculating tokens only after a setting changes. */
    public static ApexTheme current() {
        int signature = signature();
        if (cached == null || signature != cachedSignature) {
            cached = create();
            cachedSignature = signature;
        }
        return cached;
    }

    /** Legacy picker adapter: all historical theme indices resolve to Soft. */
    public static ApexTheme at(int ignoredLegacyIndex) {
        return current();
    }

    /** Stable compatibility value; 3 was the old Neumorphism slot. */
    public int index() {
        return 3;
    }

    public int textDisabled() {
        return withAlpha(textPrimary, 140);
    }

    public int textOnAccent() {
        return luminance(VisualSettings.accentColor) > 0.43f ? 0xFF152235 : 0xFFFFFFFF;
    }

    public int textWarning() {
        return surfaceToneIsDark() ? 0xFFFFD58F : 0xFF704800;
    }

    public int textShadowColor() {
        return 0x00000000;
    }

    public int textOutlineColor() {
        return 0x00000000;
    }

    public int textBackingColor() {
        return surfaceColor;
    }

    public int textBackingAlpha() {
        return 0;
    }

    public boolean needsLightTextOutline() {
        return false;
    }

    private boolean surfaceToneIsDark() {
        return luminance(surfaceColor) < 0.35f;
    }

    private static int signature() {
        int result = VisualSettings.surfaceTone;
        result = 31 * result + Float.floatToIntBits(VisualSettings.surfaceHue);
        result = 31 * result + Float.floatToIntBits(VisualSettings.surfaceLightness);
        result = 31 * result + VisualSettings.cornerRadiusMode;
        result = 31 * result + Float.floatToIntBits(VisualSettings.shadowDepth);
        result = 31 * result + VisualSettings.accentColor;
        return result;
    }

    private static ApexTheme create() {
        float hue = VisualSettings.surfaceTone == 2
                ? VisualSettings.surfaceHue : BASE_HUE;
        float lightness = switch (VisualSettings.surfaceTone) {
            case 0 -> 0.88f;
            case 1 -> 0.18f;
            default -> contrastSafeLightness(VisualSettings.surfaceLightness);
        };
        int surface = hsl(hue, 0.19f, lightness);
        boolean dark = lightness < 0.42f;
        int highlight = dark ? hsl(hue, 0.12f, Math.min(0.96f, lightness + 0.12f))
                : hsl(hue, 0.12f, Math.min(0.98f, lightness + 0.08f));
        int shadow = dark ? hsl(hue, 0.22f, Math.max(0.045f, lightness - 0.085f))
                : hsl(hue, 0.16f, Math.max(0.36f, lightness - 0.16f));
        int text = dark ? 0xFFF6F8FC : 0xFF172236;
        int muted = text;

        int radius = switch (VisualSettings.cornerRadiusMode) {
            case 0 -> 4;
            case 2 -> 28;
            default -> 14;
        };
        int depth = Math.round(VisualSettings.shadowDepth * 8.0f);
        int hover = blend(surface, dark ? 0xFFFFFFFF : 0xFF000000, dark ? 0.045f : 0.035f);
        int pressed = blend(surface, dark ? 0xFF000000 : 0xFFFFFFFF, 0.075f);
        int selected = blend(surface, VisualSettings.accentColor, 0.20f);
        int track = blend(surface, dark ? 0xFF000000 : 0xFFFFFFFF, 0.12f);

        return new ApexTheme(
                surface, 255, 0,
                highlight, 0,
                shadow, 0, radius,
                highlight, 150,
                shadow, 82,
                shadow, Math.round(34.0f + depth * 9.0f),
                text, text, muted,
                hover, pressed, selected,
                VisualSettings.accentColor, track,
                track, VisualSettings.accentColor, highlight,
                depth, highlight, shadow,
                surface, selected
        );
    }

    /**
     * Normal text is required to retain at least 7:1 contrast. Mid-luminance
     * neumorphic surfaces cannot satisfy that with either dark or light text,
     * so custom lightness is mapped to the nearest dark/light accessible band.
     */
    private static float contrastSafeLightness(float requested) {
        float value = Math.max(0.10f, Math.min(0.90f, requested));
        if (value < 0.50f) {
            return 0.12f + ((value - 0.10f) / 0.40f) * 0.16f;
        }
        return 0.72f + ((value - 0.50f) / 0.40f) * 0.18f;
    }

    private static int hsl(float hue, float saturation, float lightness) {
        float h = ((hue % 360.0f) + 360.0f) % 360.0f / 360.0f;
        float s = Math.max(0.0f, Math.min(1.0f, saturation));
        float l = Math.max(0.0f, Math.min(1.0f, lightness));
        float chroma = (1.0f - Math.abs(2.0f * l - 1.0f)) * s;
        float sector = h * 6.0f;
        float x = chroma * (1.0f - Math.abs(sector % 2.0f - 1.0f));
        float r = 0.0f, g = 0.0f, b = 0.0f;
        if (sector < 1.0f) { r = chroma; g = x; }
        else if (sector < 2.0f) { r = x; g = chroma; }
        else if (sector < 3.0f) { g = chroma; b = x; }
        else if (sector < 4.0f) { g = x; b = chroma; }
        else if (sector < 5.0f) { r = x; b = chroma; }
        else { r = chroma; b = x; }
        float m = l - chroma * 0.5f;
        return 0xFF000000
                | (Math.round((r + m) * 255.0f) << 16)
                | (Math.round((g + m) * 255.0f) << 8)
                | Math.round((b + m) * 255.0f);
    }

    private static int blend(int from, int to, float amount) {
        float t = Math.max(0.0f, Math.min(1.0f, amount));
        int r = Math.round(((from >>> 16) & 255) * (1.0f - t) + ((to >>> 16) & 255) * t);
        int g = Math.round(((from >>> 8) & 255) * (1.0f - t) + ((to >>> 8) & 255) * t);
        int b = Math.round((from & 255) * (1.0f - t) + (to & 255) * t);
        return 0xFF000000 | (r << 16) | (g << 8) | b;
    }

    private static float luminance(int color) {
        double r = linear(((color >>> 16) & 255) / 255.0);
        double g = linear(((color >>> 8) & 255) / 255.0);
        double b = linear((color & 255) / 255.0);
        return (float) (0.2126 * r + 0.7152 * g + 0.0722 * b);
    }

    private static double linear(double value) {
        return value <= 0.04045 ? value / 12.92 : Math.pow((value + 0.055) / 1.055, 2.4);
    }

    private static int withAlpha(int color, int alpha) {
        return (Math.max(0, Math.min(255, alpha)) << 24) | (color & 0x00FFFFFF);
    }
}
