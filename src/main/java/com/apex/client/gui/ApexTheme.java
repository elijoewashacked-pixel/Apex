package com.apex.client.gui;

import com.apex.client.VisualSettings;

/**
 * Single source of truth for APEX material styling.
 * Colors are ARGB; blur and alpha values are normalized 0..100 values.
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
    private static final ApexTheme[] THEMES = {
        // APEX Glass: near-black frosted acrylic with restrained crimson interaction states.
        new ApexTheme(0xFF101010, 222, 18, 0xFF3B1115, 14, 0xFF6B252B, 1, 18,
                0xFFFFFFFF, 75, 0xFF050505, 72, 0xFF000000, 110,
                0xFFF5F5F5, 0xFFC8C8C8, 0xFF858585, 0xFF291316, 0xFF1D0C0F, 0xFF3A1015,
                0xFFE50914, 0xFF676767, 0xFF343434, 0xFFE50914, 0xFFFFFFFF,
                6, 0xFF17090B, 0xFF2B0D12, 0xFF4A1B22, 0xFFE50914),
        // Frosted Glass uses a translucent blue-gray panel and a restrained 27% haze.
        new ApexTheme(0xFF607A95, 82, 90, 0xFFF8FCFF, 70, 0xFFD8E5F1, 1, 20,
                0xFFFFFFFF, 42, 0xFF526B84, 20, 0xFF0B1B2B, 48,
                0xFF000000, 0xFF080C10, 0xFF1A232C, 0xFFB8CCDE, 0xFF9CB3C8, 0xFFB7D2E8,
                0xFF29B979, 0xFF8996A7, 0xFF879BAF, 0xFF3D91BA, 0xFFFFFFFF,
                4, 0xFFE7F0F8, 0xFFBACBDD, 0xFF9FB7CE, 0xFF4B92BD),
        new ApexTheme(0xFF0E1D32, 162, 36, 0xFF9CCCF0, 32, 0xFFD6EEFF, 1, 13,
                0xFFFFFFFF, 112, 0xFF061321, 55, 0xFF000000, 88,
                0xFFF2F8FF, 0xFFD4E2EF, 0xFFA5B8CC, 0xFF345A78, 0xFF183149, 0xFF2E6385,
                0xFF31C985, 0xFF65758A, 0xFF2D435A, 0xFF78CFF0, 0xFFFFFFFF,
                5, 0xFF365A78, 0xFF203A55, 0xFF9ACDEB, 0xFF5ABCE6),
        new ApexTheme(0xFFD0D8E3, 255, 0, 0xFFFFFFFF, 12, 0xFFD0D8E3, 0, 17,
                0xFFFFFFFF, 150, 0xFF8090A4, 95, 0xFF66758A, 130,
                0xFF263448, 0xFF405269, 0xFF637287, 0xFFE1E8F0, 0xFFB6C3D1, 0xFFC3CFDC,
                0xFF2FBF7B, 0xFF8C98A8, 0xFF9BA9B9, 0xFF537EA8, 0xFFFFFFFF,
                7, 0xFFE4EAF1, 0xFFC6D0DC, 0xFFADBAC9, 0xFF5D7FA6),
        new ApexTheme(0xFF534034, 255, 0, 0xFFFFDDB8, 18, 0xFFFFD39B, 2, 9,
                0xFFFFE5C8, 192, 0xFF211711, 112, 0xFF000000, 150,
                0xFFFFF2E2, 0xFFE5CFB8, 0xFFC7AE93, 0xFF765B45, 0xFF39291F, 0xFF80624B,
                0xFF43C987, 0xFF766458, 0xFF30251D, 0xFFD2A16C, 0xFFFFEBD4,
                5, 0xFF80634C, 0xFF3E2D23, 0xFFB58A62, 0xFFFFCB8B),
        new ApexTheme(0xFF172B3D, 255, 0, 0xFF172B3D, 0, 0xFF172B3D, 0, 3,
                0xFF172B3D, 0, 0xFF172B3D, 0, 0xFF172B3D, 0,
                0xFFFFFFFF, 0xFFD5E0EA, 0xFFAAB9C8, 0xFF24475D, 0xFF0F2030, 0xFF24566A,
                0xFF2CCB7E, 0xFF69798A, 0xFF4E6173, 0xFF66D9C4, 0xFFFFFFFF,
                0, 0xFF172B3D, 0xFF172B3D, 0xFF9AB3C7, 0xFF54D2C0),
        new ApexTheme(0xFF203F60, 255, 0, 0xFFFFFFFF, 12, 0xFF6EA8E8, 1, 6,
                0xFFFFFFFF, 86, 0xFF10263D, 65, 0xFF000000, 125,
                0xFFF6FAFF, 0xFFD5E3F2, 0xFF9FB4CB, 0xFF315B83, 0xFF172F49, 0xFF2E6091,
                0xFF2FC77D, 0xFF66778B, 0xFF344B63, 0xFF5E9FE8, 0xFFFFFFFF,
                8, 0xFF2D547B, 0xFF1B3857, 0xFF9ABFEA, 0xFF5D9FE9),
        new ApexTheme(0xFFE1C9DD, 255, 0, 0xFFFFF6FF, 112, 0xFFFFF4FF, 1, 20,
                0xFFFFFFFF, 155, 0xFF9A7F9B, 58, 0xFF5C4665, 88,
                0xFF3D2942, 0xFF604B68, 0xFF806C88, 0xFFF1D9EE, 0xFFCDB3D0, 0xFFD6BBD9,
                0xFF35BE83, 0xFF9B8AA0, 0xFFB9A7C0, 0xFF9F75C4, 0xFFFFFFFF,
                9, 0xFFF0D9EE, 0xFFD5BBD7, 0xFFC6A8CC, 0xFFB27BCF),
        new ApexTheme(0xFF111B35, 172, 36, 0xFF82FFE6, 72, 0xFF7DE7E2, 1, 16,
                0xFFB4FFF4, 145, 0xFF06101F, 75, 0xFF000000, 120,
                0xFFF0FFFD, 0xFFC5E5E4, 0xFF91B9C0, 0xFF27345F, 0xFF0A1429, 0xFF254E60,
                0xFF32CC89, 0xFF65758C, 0xFF263B55, 0xFF67E6D8, 0xFFFFFFFF,
                7, 0xFF1E4160, 0xFF382754, 0xFF8CEBDD, 0xFFB29BFA),
        new ApexTheme(0xFF122943, 246, 25, 0xFFFF8DE7, 44, 0xFF7FE7F2, 1, 14,
                0xFFFFFFFF, 168, 0xFF050D1C, 82, 0xFF000000, 132,
                0xFFF7F8FF, 0xFFD7DCF2, 0xFFA5B2D1, 0xFF314A6C, 0xFF0B1B30, 0xFF285477,
                0xFF32C987, 0xFF68768F, 0xFF263B58, 0xFF68E5F2, 0xFFFFFFFF,
                8, 0xFF703EA1, 0xFF267C9B, 0xFFB7A0F6, 0xFF72E8F1)
    };

    // The client uses one shared Soft UI material in two surface modes.
    // Legacy theme indices remain readable so existing configurations stay compatible.
    private static final ApexTheme SOFT_DARK = new ApexTheme(
            0xFF1B2030, 255, 0, 0xFF30394C, 12, 0xFF2B3448, 0, 17,
            0xFF8793AA, 62, 0xFF090D17, 96, 0xFF060911, 148,
            0xFFF2F5FC, 0xFFC3CCDE, 0xFF9AA6BC,
            0xFF252D40, 0xFF131A29, 0xFF2B354C,
            0xFF6E8FE0, 0xFF66748C, 0xFF111827, 0xFF35415B, 0xFFF5F7FC,
            8, 0xFF303B55, 0xFF20283B, 0xFF7184AD, 0xFF88A8F1);
    private static final ApexTheme SOFT_LIGHT = new ApexTheme(
            0xFFE6EAF2, 255, 0, 0xFFFFFFFF, 10, 0xFFD8DFEA, 0, 17,
            0xFFFFFFFF, 178, 0xFF98A5B9, 82, 0xFF9AA7BA, 82,
            0xFF263246, 0xFF39485F, 0xFF3D4D65,
            0xFFF1F4F9, 0xFFD6DEEA, 0xFFD4DEED,
            0xFF5C83C2, 0xFFAAB5C6, 0xFFBDC8D8, 0xFF8DA6CA, 0xFFFFFFFF,
            8, 0xFFF0F3F8, 0xFFD6DEEA, 0xFF9BAAC0, 0xFF668DCB);

    public static ApexTheme current() {
        return VisualSettings.themeIndex == 3 ? SOFT_LIGHT : SOFT_DARK;
    }

    public static ApexTheme at(int index) {
        return index == 3 ? SOFT_LIGHT : SOFT_DARK;
    }

    /** Stable material slot used only to select the material's renderer. */
    public int index() {
        if (this == SOFT_DARK || this == SOFT_LIGHT) return 3;
        for (int i = 0; i < THEMES.length; i++) {
            if (this == THEMES[i]) return i;
        }
        return 3;
    }

    /** Disabled foreground is muted in hue/value, not made transparent or unreadable. */
    public int textDisabled() {
        return blendRgb(textPrimary, textMuted(), 0.68f) | 0xFF000000;
    }

    /** Correct the two light-material secondary colors that need additional contrast. */
    @Override
    public int textMuted() {
        if (this == SOFT_DARK) return 0xFFADB8CA;
        if (this == SOFT_LIGHT) return 0xFF3D4D65;
        return switch (index()) {
            case 0 -> 0xFF9A9A9A;
            case 2 -> 0xFFC1CFDC;
            case 3 -> 0xFF4E5D70;
            case 7 -> 0xFF604B68;
            default -> textMuted;
        };
    }

    /** Foreground selected against the active accent swatch. */
    public int textOnAccent() {
        float value = luminance(VisualSettings.accentColor);
        double blackContrast = (value + 0.05) / 0.05;
        double whiteContrast = 1.05 / (value + 0.05);
        return blackContrast >= whiteContrast ? 0xFF000000 : 0xFFFFFFFF;
    }

    /** Warning color chosen for the luminance of the active material. */
    public int textWarning() {
        if (this == SOFT_LIGHT) return 0xFF604000;
        if (this == SOFT_DARK) return 0xFFFFD58F;
        return switch (index()) {
            case 1, 3, 7 -> 0xFF704800;
            default -> 0xFFFFD58F;
        };
    }

    /** Small material-specific text shadow or glow. */
    public int textShadowColor() {
        return switch (index()) {
            case 1 -> 0x00000000;
            case 3, 7 -> 0x350B1724;
            case 4 -> 0xD51B1009;
            case 9 -> 0xA51C8DCC;
            default -> 0xC9000000;
        };
    }

    /** Outline tint for light-surface materials; transparent on dark materials. */
    public int textOutlineColor() {
        return switch (index()) {
            case 1 -> 0x00000000; // Frosted: plain black text, no light halo
            case 3 -> 0x55FFFFFF;
            case 7 -> 0x8FFFFFFF;
            case 9 -> 0x6659DDF4;
            default -> 0x00000000;
        };
    }

    /** Backing strip ensures text is independent of the actual world pixels behind glass. */
    public int textBackingColor() {
        return switch (index()) {
            case 0 -> 0xFF090909;
            case 1 -> 0xFFF4F8FC;
            default -> surfaceColor;
        };
    }

    /** High backing opacity keeps the worst-case black/white world pixel from lowering contrast. */
    public int textBackingAlpha() {
        // Frosted Glass uses one panel-wide haze, never individual label chips.
        return 0;
    }

    public boolean needsLightTextOutline() {
        return (textOutlineColor() >>> 24) > 0;
    }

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
}
