package com.apex.client.gui;

import com.apex.client.ApexLiquidGlass;
import com.apex.client.VisualSettings;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/** Shared, theme-parameterized primitives for the main APEX UI and both live editors. */
public final class ApexEditorComponents {
    private static final Set<String> CONTRAST_WARNED = ConcurrentHashMap.newKeySet();

    private ApexEditorComponents() {}

    public static int primaryText() { return ApexTheme.current().textPrimary(); }
    public static int secondaryText() { return ApexTheme.current().textSecondary(); }
    public static int mutedText() { return ApexTheme.current().textMuted(); }

    public static void drawText(GuiGraphics g, Font font, String text, int x, int y,
                                int color, ApexTheme theme) {
        if (text == null || text.isEmpty()) return;
        int width = font.width(text);
        int backingAlpha = theme.textBackingAlpha();
        if (backingAlpha > 0) {
            drawRounded(g, x - ApexUiMetrics.TEXT_BACKING_PAD_X, y - ApexUiMetrics.TEXT_BACKING_PAD_Y,
                    x + width + ApexUiMetrics.TEXT_BACKING_PAD_X,
                    y + font.lineHeight + ApexUiMetrics.TEXT_BACKING_PAD_Y,
                    Math.min(4, theme.cornerRadius()),
                    withAlpha(theme.textBackingColor(), backingAlpha));
        }

        int outline = theme.textOutlineColor();
        if ((outline >>> 24) > 0) {
            g.drawString(font, text, x - 1, y, outline, false);
            g.drawString(font, text, x + 1, y, outline, false);
            g.drawString(font, text, x, y - 1, outline, false);
            g.drawString(font, text, x, y + 1, outline, false);
        } else {
            int shadow = theme.textShadowColor();
            if ((shadow >>> 24) > 0) g.drawString(font, text, x + 1, y + 1, shadow, false);
        }
        g.drawString(font, text, x, y, color, false);
        warnIfLowContrast(text, color, theme);
    }

    public static void drawText(GuiGraphics g, Font font, Component text, int x, int y,
                                int color, ApexTheme theme) {
        if (text != null) drawText(g, font, text.getString(), x, y, color, theme);
    }

    /** Logs each theme/text pair once when worst-case backing contrast falls below WCAG AA. */
    private static void warnIfLowContrast(String text, int foreground, ApexTheme theme) {
        int backingAlpha = theme.textBackingAlpha();
        int backing = backingAlpha > 0 ? theme.textBackingColor() : theme.surfaceColor();
        int alpha = backingAlpha > 0 ? backingAlpha : theme.surfaceAlpha();
        int overBlack = composite(backing, 0xFF000000, alpha);
        int overWhite = composite(backing, 0xFFFFFFFF, alpha);
        int foregroundAlpha = (foreground >>> 24) & 255;
        int foregroundOverBlack = composite(foreground, overBlack, foregroundAlpha);
        int foregroundOverWhite = composite(foreground, overWhite, foregroundAlpha);
        float contrast = Math.min(contrastRatio(foregroundOverBlack, overBlack),
                contrastRatio(foregroundOverWhite, overWhite));
        String key = theme.index() + "|" + text;
        if (contrast < 4.5f && CONTRAST_WARNED.add(key)) {
            System.err.println("[Apex][contrast] Theme " + theme.index()
                    + " text '" + text + "' worst-case contrast "
                    + String.format(java.util.Locale.ROOT, "%.2f:1", contrast)
                    + " (target 4.5:1).");
        }
    }

    private static int composite(int foreground, int background, int alpha) {
        float a = Math.max(0, Math.min(255, alpha)) / 255.0f;
        int r = Math.round(((foreground >>> 16) & 255) * a + ((background >>> 16) & 255) * (1.0f - a));
        int green = Math.round(((foreground >>> 8) & 255) * a + ((background >>> 8) & 255) * (1.0f - a));
        int blue = Math.round((foreground & 255) * a + (background & 255) * (1.0f - a));
        return 0xFF000000 | (r << 16) | (green << 8) | blue;
    }

    private static float contrastRatio(int foreground, int background) {
        float a = luminance(foreground), b = luminance(background);
        float lighter = Math.max(a, b), darker = Math.min(a, b);
        return (lighter + 0.05f) / (darker + 0.05f);
    }

    private static float luminance(int color) {
        double red = linear(((color >>> 16) & 255) / 255.0);
        double green = linear(((color >>> 8) & 255) / 255.0);
        double blue = linear((color & 255) / 255.0);
        return (float) (0.2126 * red + 0.7152 * green + 0.0722 * blue);
    }

    private static double linear(double value) {
        return value <= 0.04045 ? value / 12.92 : Math.pow((value + 0.055) / 1.055, 2.4);
    }

    public static void drawGlassSurface(GuiGraphics g, int x1, int y1, int x2, int y2,
                                        int radius, int fill, int rimAlpha, int highlightAlpha,
                                        int accentColor) {
        drawGlassSurfaceForTheme(g, x1, y1, x2, y2, radius, fill,
                rimAlpha, highlightAlpha, accentColor, VisualSettings.themeIndex);
    }

    public static void drawGlassSurfaceForTheme(GuiGraphics g, int x1, int y1, int x2, int y2,
                                                int radius, int fill, int rimAlpha,
                                                int highlightAlpha, int accentColor, int themeIndex) {
        ApexTheme theme = ApexTheme.at(themeIndex);
        boolean selected = rimAlpha >= 74;
        boolean hovered = !selected && rimAlpha >= 50;
        boolean pressed = false;
        drawSurface(g, x1, y1, x2, y2, theme, accentColor,
                VisualSettings.secondaryColor, hovered, pressed, selected, true);
    }

    /** All material surfaces are rendered here; the explicit Theme argument also powers picker previews. */
    public static void drawSurface(GuiGraphics g, int x1, int y1, int x2, int y2,
                                   ApexTheme theme, int accent, int secondary,
                                   boolean hovered, boolean pressed, boolean selected) {
        drawSurface(g, x1, y1, x2, y2, theme, accent, secondary,
                hovered, pressed, selected, true);
    }

    private static void drawSurface(GuiGraphics g, int x1, int y1, int x2, int y2,
                                    ApexTheme theme, int accent, int secondary,
                                    boolean hovered, boolean pressed, boolean selected,
                                    boolean allowShadow) {
        if (x2 - x1 < 3 || y2 - y1 < 3) return;
        int index = theme.index();
        int w = x2 - x1;
        int h = y2 - y1;
        int radius = Math.max(0, Math.min(theme.cornerRadius(), Math.min(w / 2, h / 2)));
        int stateColor = selected ? theme.selectedFill()
                : pressed ? theme.pressedFill() : hovered ? theme.hoverFill() : theme.surfaceColor();
        // All materials retain their identity while the chosen accent gently tints every surface.
        float tint = selected ? 0.15f : hovered ? 0.10f : 0.055f;
        int face = blendRgb(stateColor, accent, tint);

        if (allowShadow && index != 5 && index != 3 && theme.elevation() > 0
                && theme.outerShadowAlpha() > 0) {
            int offset = Math.max(1, Math.min(3, (theme.elevation() + 3) / 5));
            drawRounded(g, x1 + offset, y1 + offset, x2 + offset, y2 + offset,
                    radius, withAlpha(theme.outerShadowColor(), theme.outerShadowAlpha()));
        }

        switch (index) {
            case 0 -> { // Liquid Glass
                boolean drawn = VisualSettings.liquidGlassEnabled
                        && ApexLiquidGlass.draw(g, x1, y1, x2, y2, VisualSettings.liquidGlassStrength);
                if (!drawn) {
                    drawRounded(g, x1, y1, x2, y2, radius, withAlpha(face, 184));
                    drawRounded(g, x1 + 1, y1 + 1, x2 - 1, y2 - 1,
                            Math.max(0, radius - 1), withAlpha(theme.hazeColor(), 28));
                }
                drawBorder(g, x1, y1, x2, y2, radius, theme, 1,
                        selected ? 210 : 148);
                drawSpecularRim(g, x1, y1, x2, y2, radius, theme);
                if (w > radius * 2 + 8 && h > 6) {
                    g.fillGradient(x1 + radius + 3, y1 + 2, x2 - radius - 3, y1 + 3,
                            withAlpha(accent, 142), withAlpha(secondary, 35));
                }
            }
            case 1 -> { // Frosted Glass: actual blurred framebuffer + a restrained translucent fallback.
                boolean blurred = VisualSettings.glassBlur
                        && ApexLiquidGlass.drawFrosted(g, x1, y1, x2, y2,
                        VisualSettings.glassBlurStrength);
                if (!blurred) {
                    drawRounded(g, x1, y1, x2, y2, radius, withAlpha(face, 88));
                    drawRounded(g, x1 + 1, y1 + 1, x2 - 1, y2 - 1,
                            Math.max(0, radius - 1), withAlpha(theme.hazeColor(), 68));
                }
                drawBorder(g, x1, y1, x2, y2, radius, theme, 1,
                        selected ? 118 : 72);
                if (w > radius * 2 + 8 && h > 7) {
                    g.fillGradient(x1 + radius + 2, y1 + 1, x2 - radius - 2, y1 + 2,
                            withAlpha(theme.specularColor(), 38), 0x00FFFFFF);
                }
            }
            case 2 -> { // Glassmorphism
                drawRounded(g, x1, y1, x2, y2, radius, withAlpha(face, theme.surfaceAlpha()));
                if (w > radius * 2 + 6 && h > 5) {
                    g.fillGradient(x1 + radius + 1, y1 + 1, x2 - radius - 1,
                            y1 + Math.max(2, h / 2),
                            withAlpha(blendRgb(theme.gradientStart(), accent, 0.25f), 78),
                            withAlpha(blendRgb(theme.gradientEnd(), secondary, 0.25f), 12));
                }
                drawBorder(g, x1, y1, x2, y2, radius, theme, 1,
                        selected ? 180 : 120);
                drawSpecularRim(g, x1, y1, x2, y2, radius, theme);
            }
            case 3 -> { // Neumorphism
                int shadow = withAlpha(theme.outerShadowColor(), theme.outerShadowAlpha());
                int light = withAlpha(theme.specularColor(), theme.specularAlpha() / 2);
                if (allowShadow) {
                    drawRounded(g, x1 + 3, y1 + 4, x2 + 3, y2 + 4, radius, shadow);
                    drawRounded(g, x1 - 2, y1 - 2, x2 - 2, y2 - 2, radius, light);
                }
                drawRounded(g, x1, y1, x2, y2, radius, withAlpha(face, 255));
                if (selected || pressed) {
                    int inset = withAlpha(theme.innerShadowColor(), theme.innerShadowAlpha() / 2);
                    drawRounded(g, x1 + 2, y1 + 2, x2 - 2, y1 + 3, 1, inset);
                    drawRounded(g, x1 + 2, y2 - 3, x2 - 2, y2 - 2, 1,
                            withAlpha(theme.specularColor(), theme.specularAlpha() / 2));
                }
            }
            case 4 -> { // Skeuomorphism
                if (allowShadow) {
                    drawRounded(g, x1 + 1, y1 + 3, x2 + 1, y2 + 3, radius,
                            withAlpha(theme.outerShadowColor(), theme.outerShadowAlpha()));
                }
                drawRounded(g, x1, y1, x2, y2, radius, withAlpha(theme.gradientStart(), 255));
                if (w > radius * 2 + 6) {
                    g.fillGradient(x1 + radius + 1, y1 + 1, x2 - radius - 1, y2 - 1,
                            withAlpha(blendRgb(theme.gradientEnd(), accent, 0.12f), 255),
                            withAlpha(blendRgb(face, secondary, 0.10f), 255));
                }
                drawRounded(g, x1 + 1, y1 + 1, x2 - 1, y1 + 2, Math.min(radius, 2),
                        withAlpha(theme.specularColor(), theme.specularAlpha()));
                drawRounded(g, x1 + 2, y2 - 3, x2 - 2, y2 - 1, Math.min(radius, 2),
                        withAlpha(theme.innerShadowColor(), theme.innerShadowAlpha()));
                drawBorder(g, x1, y1, x2, y2, radius, theme, 2,
                        selected ? 200 : 155);
            }
            case 5 -> { // Flat Design: no blur, gradients, shadows, or bevels.
                drawRounded(g, x1, y1, x2, y2, radius, withAlpha(face, 255));
                if (selected) {
                    drawRounded(g, x1, y1, x1 + Math.min(3, w), y2, 1,
                            withAlpha(accent, 255));
                }
            }
            case 6 -> { // Material Design
                drawRounded(g, x1, y1, x2, y2, radius, withAlpha(face, 255));
                if (theme.borderWidth() > 0) {
                    drawBorder(g, x1, y1, x2, y2, radius, theme,
                            theme.borderWidth(), selected ? 220 : 120);
                }
                if (selected || pressed) {
                    drawRounded(g, x1 + 1, y1 + 1, x2 - 1, y1 + 2, 1,
                            withAlpha(theme.specularColor(), Math.min(56, theme.specularAlpha() / 2)));
                }
            }
            case 7 -> { // Claymorphism
                if (allowShadow) {
                    drawRounded(g, x1 + 2, y1 + 4, x2 + 2, y2 + 4, radius,
                            withAlpha(theme.outerShadowColor(), theme.outerShadowAlpha()));
                    drawRounded(g, x1 - 1, y1 - 1, x2 - 1, y2 - 1, radius,
                            withAlpha(theme.specularColor(), theme.specularAlpha() / 2));
                }
                drawRounded(g, x1, y1, x2, y2, radius, withAlpha(face, 255));
                if (w > radius * 2 + 8 && h > 5) {
                    g.fillGradient(x1 + radius + 2, y1 + 1, x2 - radius - 2,
                            y1 + Math.max(2, h / 3),
                            withAlpha(theme.gradientStart(), 75),
                            withAlpha(theme.gradientEnd(), 12));
                }
                if (selected) drawBorder(g, x1, y1, x2, y2, radius, theme, 1, 150);
            }
            case 8 -> { // Aurora UI
                drawRounded(g, x1, y1, x2, y2, radius, withAlpha(face, theme.surfaceAlpha()));
                int blobHeight = Math.max(3, Math.min(14, h / 3));
                g.fillGradient(x1 + radius, y1 + 1, x1 + w / 2, y1 + blobHeight,
                        withAlpha(blendRgb(theme.gradientStart(), secondary, 0.30f), theme.hazeAlpha()),
                        withAlpha(secondary, 0));
                g.fillGradient(x1 + w / 2, y1 + 1, x2 - radius, y1 + blobHeight,
                        withAlpha(blendRgb(theme.gradientEnd(), accent, 0.35f), theme.hazeAlpha()),
                        withAlpha(accent, 0));
                drawBorder(g, x1, y1, x2, y2, radius, theme, 1,
                        selected ? 185 : 120);
            }
            case 9 -> { // Holographic UI
                drawRounded(g, x1, y1, x2, y2, radius, withAlpha(face, theme.surfaceAlpha()));
                int bandY = y1 + Math.max(2, h / 4);
                if (w > radius * 2 + 6) {
                    g.fillGradient(x1 + radius, bandY, x2 - radius,
                            Math.min(y2 - 1, bandY + Math.max(3, h / 5)),
                            withAlpha(blendRgb(theme.gradientStart(), accent, 0.42f), 120),
                            withAlpha(blendRgb(theme.gradientEnd(), secondary, 0.42f), 106));
                    for (int scan = y1 + 4; scan < y2 - 3; scan += 5) {
                        g.fill(x1 + radius, scan, x2 - radius, scan + 1,
                                withAlpha(scan % 10 == 0 ? accent : secondary, 24));
                    }
                }
                drawBorder(g, x1, y1, x2, y2, radius, theme, 1,
                        selected ? 225 : 150);
                drawSpecularRim(g, x1, y1, x2, y2, radius, theme);
            }
            default -> drawRounded(g, x1, y1, x2, y2, radius, withAlpha(face, 255));
        }
    }

    private static void drawBorder(GuiGraphics g, int x1, int y1, int x2, int y2,
                                   int radius, ApexTheme theme, int width, int alpha) {
        width = Math.max(0, Math.min(3, width));
        if (width == 0 || x2 <= x1 || y2 <= y1) return;
        int c = withAlpha(theme.borderColor(), alpha);
        int inset = Math.min(Math.max(1, radius / 2), Math.min(x2 - x1, y2 - y1) / 2);
        g.fill(x1 + inset, y1, x2 - inset, y1 + width, c);
        g.fill(x1 + inset, y2 - width, x2 - inset, y2, c);
        g.fill(x1, y1 + inset, x1 + width, y2 - inset, c);
        g.fill(x2 - width, y1 + inset, x2, y2 - inset, c);
    }

    private static void drawSpecularRim(GuiGraphics g, int x1, int y1, int x2, int y2,
                                        int radius, ApexTheme theme) {
        if (x2 - x1 <= radius * 2 + 4 || theme.specularAlpha() <= 0 || y2 - y1 < 6) return;
        g.fillGradient(x1 + radius + 2, y1 + 1, x2 - radius - 2,
                Math.min(y2 - 1, y1 + Math.max(2, (y2 - y1) / 5)),
                withAlpha(theme.specularColor(), theme.specularAlpha()),
                withAlpha(theme.specularColor(), 0));
    }

    public static void drawButton(GuiGraphics g, Font font, int x, int y, int w, int h,
                                  String label, boolean enabled, boolean hovered, boolean selected) {
        drawButton(g, font, x, y, w, h, label, ApexTheme.current(),
                VisualSettings.accentColor, VisualSettings.secondaryColor, enabled, hovered, selected);
    }

    public static void drawButton(GuiGraphics g, Font font, int x, int y, int w, int h,
                                  String label, ApexTheme theme, int accent, int secondary,
                                  boolean enabled, boolean hovered, boolean selected) {
        drawSurface(g, x, y, x + w, y + h, theme, accent, secondary, hovered, false, selected);
        String display = font.width(label) > w - 12
                ? font.plainSubstrByWidth(label, Math.max(1, w - 12)) : label;
        int color = enabled ? theme.textPrimary() : theme.textDisabled();
        drawText(g, font, display, x + (w - font.width(display)) / 2,
                y + (h - font.lineHeight) / 2 + 1, color, theme);
    }

    public static void drawTab(GuiGraphics g, Font font, int x, int y, int w, int h,
                               String label, boolean active, boolean hovered) {
        drawTab(g, font, x, y, w, h, label, ApexTheme.current(),
                VisualSettings.accentColor, VisualSettings.secondaryColor, active, hovered);
    }

    public static void drawTab(GuiGraphics g, Font font, int x, int y, int w, int h,
                               String label, ApexTheme theme, int accent, int secondary,
                               boolean active, boolean hovered) {
        drawSurface(g, x, y, x + w, y + h, theme, accent, secondary, hovered, false, active);
        if (active) {
            drawRounded(g, x + 8, y + 1, x + w - 8, y + 2, 1, withAlpha(accent, 220));
            drawRounded(g, x + 8, y + h - 2, x + w - 8, y + h - 1, 1, withAlpha(secondary, 170));
        }
        String shown = font.width(label) > w - 12
                ? font.plainSubstrByWidth(label, Math.max(1, w - 12)) : label;
        drawText(g, font, shown, x + (w - font.width(shown)) / 2,
                y + (h - font.lineHeight) / 2,
                active ? theme.textPrimary() : theme.textSecondary(), theme);
    }

    public static int themeRadius() { return ApexTheme.current().cornerRadius(); }

    public static void drawToggle(GuiGraphics g, int x, int y, int w, int h, float progress) {
        drawToggle(g, x, y, w, h, ApexTheme.current(), progress);
    }

    public static void drawToggle(GuiGraphics g, int x, int y, int w, int h,
                                  ApexTheme theme, float progress) {
        float amount = Math.max(0.0f, Math.min(1.0f, progress));
        int track = blendRgb(theme.toggleOff(), theme.toggleOn(), amount);
        drawRounded(g, x, y + 1, x + w, y + h + 1, h / 2,
                withAlpha(theme.outerShadowColor(), Math.max(28, theme.outerShadowAlpha() / 2)));
        drawRounded(g, x, y, x + w, y + h, h / 2, track);
        if (theme.specularAlpha() > 0) {
            drawRounded(g, x + 1, y + 1, x + w - 1, y + 2, Math.max(1, h / 3),
                    withAlpha(theme.specularColor(), Math.min(75, theme.specularAlpha() / 2)));
        }
        int knob = Math.max(8, h - 6);
        int knobX = x + 3 + Math.round((w - knob - 6) * amount);
        drawRounded(g, knobX, y + 3, knobX + knob, y + 3 + knob, knob / 2,
                withAlpha(theme.outerShadowColor(), 95));
        drawRounded(g, knobX, y + 2, knobX + knob, y + 2 + knob, knob / 2, 0xFFF9FBFF);
        drawRounded(g, knobX + 2, y + 3, knobX + knob - 2, y + 5, 1,
                withAlpha(theme.specularColor(), 118));
    }

    public static void drawSwitch(GuiGraphics g, int x, int y, int w, int h, float progress) {
        drawToggle(g, x, y, w, h, progress);
    }

    public static void drawPill(GuiGraphics g, Font font, int x, int y, int w, int h,
                                String label, boolean active, int accentColor) {
        drawPill(g, font, x, y, w, h, label, ApexTheme.current(), active);
    }

    public static void drawPill(GuiGraphics g, Font font, int x, int y, int w, int h,
                                String label, ApexTheme theme, boolean active) {
        drawButton(g, font, x, y, w, h, label, theme, VisualSettings.accentColor,
                VisualSettings.secondaryColor, true, false, active);
    }

    public static void drawSlider(GuiGraphics g, Font font, String label,
                                  int x, int y, int w, int h,
                                  double value, double min, double max,
                                  int accentColor, boolean enabled, boolean hovered) {
        drawSlider(g, font, label, x, y, w, h, value, min, max,
                ApexTheme.current(), accentColor, VisualSettings.secondaryColor, enabled, hovered);
    }

    public static void drawSlider(GuiGraphics g, Font font, String label,
                                  int x, int y, int w, int h, double value, double min, double max,
                                  ApexTheme theme, int accent, int secondary,
                                  boolean enabled, boolean hovered) {
        drawSurface(g, x, y, x + w, y + h, theme, accent, secondary, hovered, false, false);
        String formatted = String.format(java.util.Locale.ROOT,
                max - min <= 2.5 ? "%.2f" : "%.0f", value);
        int valueWidth = font.width(formatted);
        int labelMax = Math.max(1, w - valueWidth - 24);
        String shown = font.width(label) > labelMax
                ? font.plainSubstrByWidth(label, labelMax) : label;
        drawText(g, font, shown, x + 8, y + 3,
                enabled ? theme.textPrimary() : theme.textDisabled(), theme);
        drawText(g, font, formatted, x + w - valueWidth - 8, y + 3,
                theme.textSecondary(), theme);

        int trackX = x + ApexUiMetrics.SLIDER_TRACK_INSET;
        int trackRight = x + w - ApexUiMetrics.SLIDER_TRACK_INSET;
        int trackY = y + h - ApexUiMetrics.SLIDER_TRACK_BOTTOM;
        int trackW = Math.max(1, trackRight - trackX);
        double amount = Math.max(0.0, Math.min(1.0,
                (value - min) / Math.max(0.000001, max - min)));
        int knobX = trackX + (int) Math.round(trackW * amount);
        int knobLeft = Math.max(trackX, Math.min(trackRight - 7, knobX - 4));
        drawRounded(g, trackX, trackY, trackRight, trackY + 3, 2, theme.sliderTrack());
        drawRounded(g, trackX, trackY, Math.max(trackX + 1, knobX), trackY + 3, 2,
                withAlpha(blendRgb(theme.sliderFill(), accent, 0.22f), enabled ? 255 : 100));
        drawRounded(g, knobLeft, trackY - ApexUiMetrics.SLIDER_KNOB_HALF + 1,
                knobLeft + ApexUiMetrics.SLIDER_KNOB_SIZE, trackY + ApexUiMetrics.SLIDER_KNOB_HALF + 1, 4,
                withAlpha(theme.outerShadowColor(), 90));
        drawRounded(g, knobLeft, trackY - ApexUiMetrics.SLIDER_KNOB_HALF,
                knobLeft + ApexUiMetrics.SLIDER_KNOB_SIZE, trackY + ApexUiMetrics.SLIDER_KNOB_HALF, 4,
                hovered ? theme.textPrimary() : theme.sliderKnob());
    }

    public static void drawCard(GuiGraphics g, int x, int y, int w, int h,
                                boolean hovered, boolean selected) {
        drawCard(g, x, y, w, h, ApexTheme.current(), hovered, selected);
    }

    public static void drawCard(GuiGraphics g, int x, int y, int w, int h,
                                ApexTheme theme, boolean hovered, boolean selected) {
        drawSurface(g, x, y, x + w, y + h, theme,
                VisualSettings.accentColor, VisualSettings.secondaryColor,
                hovered, false, selected);
    }

    public static void drawRow(GuiGraphics g, int x, int y, int w, int h,
                               ApexTheme theme, boolean hovered, boolean selected) {
        // Rows deliberately omit external drop shadows so adjacent rows cannot bleed outside the stack.
        drawSurface(g, x, y, x + w, y + h, theme,
                VisualSettings.accentColor, VisualSettings.secondaryColor,
                hovered, false, selected, false);
    }

    public static void drawRadialSegment(GuiGraphics g, int cx, int cy, int[][] spans,
                                         int themeIndex, int accent, int secondary,
                                         float hover, boolean selected) {
        drawRadialSegment(g, cx, cy, spans, ApexTheme.at(themeIndex), accent, secondary, hover, selected);
    }

    public static void drawRadialSegment(GuiGraphics g, int cx, int cy, int[][] spans,
                                         ApexTheme theme, int accent, int secondary,
                                         float hover, boolean selected) {
        float emphasis = selected ? 1.0f : Math.max(0.0f, Math.min(1.0f, hover));
        int index = theme.index();
        for (int[] span : spans) {
            float vertical = Math.max(0.0f, Math.min(1.0f, (span[1] + 142.0f) / 284.0f));
            int material = blendRgb(theme.radialIdle(), theme.radialSelected(), emphasis);
            int spectral = blendRgb(accent, secondary, vertical);
            float blend = index == 5 ? 0.0f : selected ? 0.65f : 0.18f + hover * 0.24f;
            int color = blendRgb(material, spectral, blend);
            int alpha = selected ? 230 : Math.round(150 + hover * 52);
            g.fill(cx + span[0], cy + span[1], cx + span[2], cy + span[1] + 1,
                    withAlpha(color, alpha));
        }
    }

    public static void drawSwatch(GuiGraphics g, int x, int y, int w, int h,
                                  int color, boolean selected, boolean hovered) {
        drawSwatch(g, x, y, w, h, color, ApexTheme.current(), selected, hovered);
    }

    public static void drawSwatch(GuiGraphics g, int x, int y, int w, int h,
                                  int color, ApexTheme theme, boolean selected, boolean hovered) {
        int index = theme.index();
        int outline = selected ? (theme.needsLightTextOutline() ? 0xFF26384A : theme.textPrimary())
                : theme.borderColor();
        int outlineAlpha = selected ? 245 : hovered ? 175 : Math.max(45, theme.borderWidth() * 75);
        int radius = index == 5 ? 1 : Math.min(theme.cornerRadius(), index == 7 ? 8 : 5);
        if (index == 3) {
            drawRounded(g, x + 2, y + 3, x + w + 2, y + h + 3, radius,
                    withAlpha(theme.outerShadowColor(), theme.outerShadowAlpha()));
            drawRounded(g, x - 1, y - 1, x + w - 1, y + h - 1, radius,
                    withAlpha(theme.specularColor(), theme.specularAlpha() / 2));
        }
        if (selected || hovered) {
            drawRounded(g, x - ApexUiMetrics.SWATCH_SELECTION_PAD,
                    y - ApexUiMetrics.SWATCH_SELECTION_PAD,
                    x + w + ApexUiMetrics.SWATCH_SELECTION_PAD,
                    y + h + ApexUiMetrics.SWATCH_SELECTION_PAD, radius + 2,
                    withAlpha(outline, outlineAlpha));
        }
        drawRounded(g, x, y, x + w, y + h, radius, color);
        if (index == 4) {
            drawRounded(g, x + 1, y + 1, x + w - 1, y + 2, 1, 0xBFFFFFFF);
        }
        if (selected) {
            int check = theme.needsLightTextOutline() ? 0xFF203246 : 0xFFFFFFFF;
            drawRounded(g, x + w / 2 - 3, y + h / 2 - 1,
                    x + w / 2 + 3, y + h / 2 + 2, 1, check);
        }
    }

    public static void drawScrollbar(GuiGraphics g, int x, int top, int bottom,
                                     int viewportHeight, int contentHeight, int scroll, int accentColor) {
        ApexTheme theme = ApexTheme.current();
        int trackHeight = Math.max(1, bottom - top);
        if (contentHeight <= viewportHeight || contentHeight <= 0) return;
        int thumbHeight = Math.max(24, Math.min(trackHeight,
                Math.round(trackHeight * (viewportHeight / (float) contentHeight))));
        int travel = Math.max(0, trackHeight - thumbHeight);
        int maxScroll = Math.max(1, contentHeight - viewportHeight);
        int thumbY = top + Math.round(travel * (scroll / (float) maxScroll));
        drawRounded(g, x, top, x + 2, bottom, 1, withAlpha(theme.sliderTrack(), 150));
        drawRounded(g, x - 1, thumbY, x + 3, thumbY + thumbHeight, 2, theme.sliderFill());
    }

    public static void drawFrostedOverlay(GuiGraphics g, int x1, int y1, int x2, int y2,
                                          float opacity, int accentColor) {
        float amount = Math.max(0.0f, Math.min(1.0f, opacity));
        if (x2 <= x1 || y2 <= y1 || amount <= 0.001f) return;
        ApexTheme theme = ApexTheme.current();
        int w = x2 - x1, h = y2 - y1;
        int r = Math.min(theme.cornerRadius(), Math.min(w / 2, h / 2));
        boolean drawn = theme.index() == 1 && VisualSettings.glassBlur
                && ApexLiquidGlass.drawFrosted(g, x1, y1, x2, y2, VisualSettings.glassBlurStrength);
        if (!drawn) drawSurface(g, x1, y1, x2, y2, theme,
                accentColor, VisualSettings.secondaryColor, false, false, false);
        drawBorder(g, x1, y1, x2, y2, r, theme, Math.max(1, theme.borderWidth()),
                Math.round(110.0f * amount));
    }

    public static void drawRounded(GuiGraphics g, int x1, int y1, int x2, int y2,
                                   int radius, int color) {
        if (x2 <= x1 || y2 <= y1) return;
        int r = Math.max(0, Math.min(radius, Math.min((x2 - x1) / 2, (y2 - y1) / 2)));
        if (r == 0) {
            g.fill(x1, y1, x2, y2, color);
            return;
        }
        g.fill(x1 + r, y1, x2 - r, y2, color);
        g.fill(x1, y1 + r, x2, y2 - r, color);
        for (int row = 0; row < r; row++) {
            double dy = r - row - 0.5;
            int inset = r - (int) Math.floor(Math.sqrt(r * r - dy * dy));
            g.fill(x1 + inset, y1 + row, x2 - inset, y1 + row + 1, color);
            g.fill(x1 + inset, y2 - row - 1, x2 - inset, y2 - row, color);
        }
    }

    public static boolean contains(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx <= x + w && my >= y && my <= y + h;
    }

    public static int withAlpha(int color, int alpha) {
        return (Math.max(0, Math.min(255, alpha)) << 24) | (color & 0x00FFFFFF);
    }

    private static int blendRgb(int from, int to, float amount) {
        float t = Math.max(0.0f, Math.min(1.0f, amount));
        int red = Math.round(((from >>> 16) & 255) * (1.0f - t) + ((to >>> 16) & 255) * t);
        int green = Math.round(((from >>> 8) & 255) * (1.0f - t) + ((to >>> 8) & 255) * t);
        int blue = Math.round((from & 255) * (1.0f - t) + (to & 255) * t);
        return 0xFF000000 | (red << 16) | (green << 8) | blue;
    }
}
