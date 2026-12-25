package com.apex.client.gui;

import com.apex.client.VisualSettings;
import net.minecraft.world.item.Item;

/**
 * Runtime material adapter for the original 0.9.7 appearance library.
 * All theme names and palettes remain defined by ApexClassicTheme; this class
 * exposes the surface properties expected by the 0.12.x editors and controls.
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
    private static final ApexTheme[] THEMES = buildThemes();

    private static ApexTheme[] buildThemes() {
        ApexTheme[] result = new ApexTheme[ApexClassicTheme.count()];
        for (int i = 0; i < result.length; i++) result[i] = fromPalette(i);
        return result;
    }

    private static ApexTheme fromPalette(int index) {
        ApexClassicTheme.Palette p = ApexClassicTheme.get(index);
        int shadowAlpha = (p.shadow() >>> 24) & 255;
        int surfaceAlpha = (p.panel() >>> 24) & 255;
        int hazeAlpha = (p.header() >>> 24) & 255;
        int radius = ApexClassicTheme.surfaceRadius(index);
        int borderWidth = ApexClassicTheme.borderStyle(index) == 3 ? 0 : 1;
        return new ApexTheme(
                p.panel(), surfaceAlpha, 0,
                p.header(), hazeAlpha,
                p.border(), borderWidth, radius,
                p.accentBright(), 88,
                p.shadow(), Math.min(120, shadowAlpha),
                p.shadow(), Math.min(180, shadowAlpha),
                p.text(), p.secondary(), p.muted(),
                p.navHover(), p.navSelected(), p.cardEnabled(),
                p.toggleOn(), p.toggleOff(),
                p.search(), p.accent(), p.toggleKnob(),
                shadowAlpha == 0 ? 0 : 6,
                p.accentSoft(), p.accentBright(),
                p.navIdle(), p.navSelected());
    }

    public static ApexTheme current() {
        return withCustomColors(at(VisualSettings.themeIndex),
                VisualSettings.accentColor, VisualSettings.secondaryColor);
    }

    public static ApexTheme at(int index) {
        return THEMES[clamp(index, 0, THEMES.length - 1)];
    }

    /** Compatibility alias used by older menu widgets. */
    public static ApexClassicTheme.Palette get(int index) {
        return ApexClassicTheme.get(index);
    }

    public static int count() { return ApexClassicTheme.count(); }
    public static String name(int index) { return ApexClassicTheme.name(index); }
    public static String subtitle(int index) { return ApexClassicTheme.subtitle(index); }
    public static Item iconItem(int index) { return ApexClassicTheme.iconItem(index); }
    public static Item ornamentItem(int theme, int ornament) {
        return ApexClassicTheme.ornamentItem(theme, ornament);
    }
    public static int surfaceRadius(int index) { return ApexClassicTheme.surfaceRadius(index); }
    public static int borderStyle(int index) { return ApexClassicTheme.borderStyle(index); }

    public static ApexTheme withCustomColors(ApexTheme base, int primary, int secondary) {
        int primaryColor = primary | 0xFF000000;
        int secondaryColor = secondary | 0xFF000000;
        int soft = blendRgb(primaryColor, secondaryColor, 0.38f);
        // Preserve each preset's carefully balanced state colors while letting custom accents
        // influence them lightly. This keeps pale themes pale and dark themes dark.
        int hover = blendRgb(base.hoverFill, primaryColor, 0.06f);
        int pressed = blendRgb(base.pressedFill, primaryColor, 0.08f);
        int selected = blendRgb(base.selectedFill, primaryColor, 0.08f);
        return new ApexTheme(
                base.surfaceColor, base.surfaceAlpha, base.blur,
                base.hazeColor, base.hazeAlpha,
                blendRgb(base.borderColor, secondaryColor, 0.42f), base.borderWidth, base.cornerRadius,
                secondaryColor, base.specularAlpha,
                base.innerShadowColor, base.innerShadowAlpha,
                base.outerShadowColor, base.outerShadowAlpha,
                base.textPrimary, base.textSecondary, base.textMuted,
                hover, pressed, selected,
                primaryColor, base.toggleOff,
                base.sliderTrack, primaryColor, base.sliderKnob,
                base.elevation, soft, secondaryColor,
                base.radialIdle, primaryColor);
    }

    /** Actual classic-preset index, independent of custom accent colors. */
    public int index() {
        for (int i = 0; i < THEMES.length; i++) {
            if (surfaceColor == THEMES[i].surfaceColor
                    && cornerRadius == THEMES[i].cornerRadius
                    && textPrimary == THEMES[i].textPrimary) return i;
        }
        return clamp(VisualSettings.themeIndex, 0, THEMES.length - 1);
    }

    /** Maps each classic preset to a surface treatment supported by the 0.12 renderer. */
    public int styleIndex() {
        return switch (index()) {
            case 0, 1, 2 -> 0;    // Petal, Midnight and Crimson Edge use the framed 0.9.1 material language.
            case 3, 4 -> 2;       // Liquid Glass / Glassmorphism
            case 5 -> 3;          // Neumorphic
            case 6 -> 4;          // Skeuomorphic
            case 7 -> 5;          // Slate
            case 8 -> 6;          // Material
            case 9 -> 5;          // Retired Claymorphic slot resolves to Slate
            case 10 -> 8;         // Aurora
            case 11 -> 9;         // Holographic
            case 12 -> 1;         // Frosted Glass
            default -> 5;
        };
    }

    public int textDisabled() {
        return blendRgb(textPrimary, textMuted(), 0.68f) | 0xFF000000;
    }

    @Override
    public int textMuted() {
        return textMuted;
    }

    public int textOnAccent() {
        float value = luminance(VisualSettings.accentColor);
        double blackContrast = (value + 0.05) / 0.05;
        double whiteContrast = 1.05 / (value + 0.05);
        return blackContrast >= whiteContrast ? 0xFF000000 : 0xFFFFFFFF;
    }

    public int textWarning() {
        return index() == 0 || index() == 5 || index() == 7 || index() == 12
                ? 0xFF704800 : 0xFFFFD58F;
    }

    public int textShadowColor() {
        return withAlpha(outerShadowColor, Math.max(40, Math.min(210, outerShadowAlpha)));
    }

    public int textOutlineColor() {
        return switch (index()) {
            case 0, 5, 7, 12 -> 0x00000000;
            default -> 0x00000000;
        };
    }

    public int textBackingColor() { return surfaceColor; }
    public int textBackingAlpha() { return 0; }
    public boolean needsLightTextOutline() { return false; }

    private static int withAlpha(int color, int alpha) {
        return (Math.max(0, Math.min(255, alpha)) << 24) | (color & 0x00FFFFFF);
    }

    private static int blendRgb(int from, int to, float amount) {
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

    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }
}
