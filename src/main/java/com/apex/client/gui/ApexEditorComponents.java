package com.apex.client.gui;

import com.apex.client.ApexLiquidGlass;
import com.apex.client.VisualSettings;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;

/** Theme-aware reusable components for every APEX screen and editor. */
public final class ApexEditorComponents {
    private ApexEditorComponents() {}

    public static int primaryText() { return ApexTheme.current().textPrimary(); }
    public static int secondaryText() { return ApexTheme.current().textSecondary(); }
    public static int mutedText() { return ApexTheme.current().textMuted(); }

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
        if (x2 - x1 < 4 || y2 - y1 < 4) return;
        int w = x2 - x1, h = y2 - y1;
        int r = Math.max(0, Math.min(theme.cornerRadius(), Math.min(w / 2, h / 2)));
        boolean selected = rimAlpha >= 74;
        boolean hovered = !selected && rimAlpha >= 50;
        int face = selected ? theme.selectedFill() : hovered ? theme.hoverFill() : theme.surfaceColor();

        if (theme.elevation() > 0 && theme.outerShadowAlpha() > 0) {
            int offset = Math.max(1, Math.min(5, (theme.elevation() + 2) / 3));
            drawRounded(g, x1 + offset, y1 + offset, x2 + offset, y2 + offset,
                    r, withAlpha(theme.outerShadowColor(), theme.outerShadowAlpha()));
        }

        switch (themeIndex) {
            case 0 -> {
                if (VisualSettings.liquidGlassEnabled && w >= 150 && h >= 34
                        && ApexLiquidGlass.draw(g, x1, y1, x2, y2, VisualSettings.liquidGlassStrength)) return;
                drawRounded(g, x1, y1, x2, y2, r,
                        withAlpha(face, Math.max(theme.surfaceAlpha(), highlightAlpha + 100)));
                drawRounded(g, x1 + 1, y1 + 1, x2 - 1, y2 - 1, Math.max(0, r - 1),
                        withAlpha(theme.hazeColor(), theme.hazeAlpha()));
                drawSpecularRim(g, x1, y1, x2, y2, r, theme);
            }
            case 1 -> {
                drawRounded(g, x1, y1, x2, y2, r, withAlpha(face, theme.surfaceAlpha()));
                int haze = Math.min(205, theme.hazeAlpha() + theme.blur());
                drawRounded(g, x1 + 1, y1 + 1, x2 - 1, y2 - 1, Math.max(0, r - 1),
                        withAlpha(theme.hazeColor(), haze));
                if (w > 2 * r + 4) g.fillGradient(x1 + r + 2, y1 + 1, x2 - r - 2,
                        y1 + Math.max(2, h / 2), withAlpha(theme.specularColor(), theme.specularAlpha()),
                        withAlpha(theme.hazeColor(), 0));
                drawBorder(g, x1, y1, x2, y2, r, theme, Math.max(16, theme.borderWidth()));
            }
            case 2 -> {
                drawRounded(g, x1, y1, x2, y2, r, withAlpha(face, theme.surfaceAlpha()));
                if (w > 2 * r + 4) g.fillGradient(x1 + r + 1, y1 + 1, x2 - r - 1,
                        y1 + Math.max(2, h / 2), withAlpha(theme.gradientStart(), 70),
                        withAlpha(theme.gradientEnd(), 12));
                drawBorder(g, x1, y1, x2, y2, r, theme, theme.borderWidth());
                drawSpecularRim(g, x1, y1, x2, y2, r, theme);
            }
            case 3 -> {
                drawRounded(g, x1 + 2, y1 + 3, x2 + 2, y2 + 3, r,
                        withAlpha(theme.outerShadowColor(), theme.outerShadowAlpha()));
                drawRounded(g, x1 - 1, y1 - 1, x2 - 1, y2 - 1, r,
                        withAlpha(theme.specularColor(), theme.specularAlpha() / 2));
                drawRounded(g, x1, y1, x2, y2, r, withAlpha(face, 255));
                if (selected || hovered) {
                    drawRounded(g, x1 + 2, y1 + 2, x2 - 2, y2 - 2,
                            Math.max(0, r - 2), withAlpha(theme.innerShadowColor(), theme.innerShadowAlpha() / 2));
                }
            }
            case 4 -> {
                drawRounded(g, x1 + 1, y1 + 3, x2 + 1, y2 + 3, r,
                        withAlpha(theme.outerShadowColor(), theme.outerShadowAlpha()));
                drawRounded(g, x1, y1, x2, y2, r, withAlpha(theme.gradientStart(), 255));
                if (w > 2 * r + 4) g.fillGradient(x1 + r + 1, y1 + 1, x2 - r - 1, y2 - 1,
                        withAlpha(theme.gradientEnd(), 255), withAlpha(face, 255));
                drawRounded(g, x1 + 1, y1 + 1, x2 - 1, y1 + 2, Math.min(r, 2),
                        withAlpha(theme.specularColor(), theme.specularAlpha()));
                drawRounded(g, x1 + 2, y2 - 3, x2 - 2, y2 - 1, Math.min(r, 2),
                        withAlpha(theme.innerShadowColor(), theme.innerShadowAlpha()));
                drawBorder(g, x1, y1, x2, y2, r, theme, theme.borderWidth());
            }
            case 5 -> drawRounded(g, x1, y1, x2, y2, r, withAlpha(face, 255));
            case 6 -> {
                drawRounded(g, x1, y1, x2, y2, r, withAlpha(face, 255));
                if (theme.borderWidth() > 0) drawBorder(g, x1, y1, x2, y2, r, theme, theme.borderWidth());
                if (selected || hovered) drawRounded(g, x1, y1, x2, y2, r,
                        withAlpha(theme.specularColor(), Math.min(40, theme.specularAlpha() / 3)));
            }
            case 7 -> {
                drawRounded(g, x1 + 2, y1 + 4, x2 + 2, y2 + 4, r,
                        withAlpha(theme.outerShadowColor(), theme.outerShadowAlpha()));
                drawRounded(g, x1 + 1, y1 + 1, x2 + 1, y2 + 1, r,
                        withAlpha(theme.specularColor(), theme.specularAlpha() / 2));
                drawRounded(g, x1, y1, x2, y2, r, withAlpha(face, theme.surfaceAlpha()));
                if (w > 2 * r + 4) g.fillGradient(x1 + r + 2, y1 + 1, x2 - r - 2,
                        y1 + Math.max(2, h / 2), withAlpha(theme.gradientStart(), 54),
                        withAlpha(theme.gradientEnd(), 12));
            }
            case 8 -> {
                drawRounded(g, x1, y1, x2, y2, r, withAlpha(face, theme.surfaceAlpha()));
                int blobH = Math.max(3, Math.min(12, h / 3));
                g.fillGradient(x1 + r, y1 + 1, x1 + w / 2, y1 + blobH,
                        withAlpha(VisualSettings.secondaryColor, theme.hazeAlpha()),
                        withAlpha(VisualSettings.secondaryColor, 0));
                g.fillGradient(x1 + w / 2, y1 + 1, x2 - r, y1 + blobH,
                        withAlpha(VisualSettings.accentColor, theme.hazeAlpha()),
                        withAlpha(VisualSettings.accentColor, 0));
                drawBorder(g, x1, y1, x2, y2, r, theme, theme.borderWidth());
            }
            case 9 -> {
                drawRounded(g, x1, y1, x2, y2, r, withAlpha(face, theme.surfaceAlpha()));
                int bandY = y1 + Math.max(2, h / 4);
                g.fillGradient(x1 + r, bandY, x2 - r,
                        Math.min(y2 - 1, bandY + Math.max(3, h / 5)),
                        withAlpha(theme.gradientStart(), 105), withAlpha(theme.gradientEnd(), 95));
                drawBorder(g, x1, y1, x2, y2, r, theme, theme.borderWidth());
                drawSpecularRim(g, x1, y1, x2, y2, r, theme);
            }
        }
    }

    private static void drawBorder(GuiGraphics g, int x1, int y1, int x2, int y2,
                                   int radius, ApexTheme theme, int requestedWidth) {
        int width = Math.max(0, Math.min(3, requestedWidth));
        if (width <= 0) return;
        int border = withAlpha(theme.borderColor(), Math.max(24, Math.min(190, 110 + theme.borderWidth() * 30)));
        int inset = Math.max(1, radius / 2);
        g.fill(x1 + inset, y1, x2 - inset, y1 + width, border);
        g.fill(x1 + inset, y2 - width, x2 - inset, y2, border);
        g.fill(x1, y1 + inset, x1 + width, y2 - inset, border);
        g.fill(x2 - width, y1 + inset, x2, y2 - inset, border);
    }

    private static void drawSpecularRim(GuiGraphics g, int x1, int y1, int x2, int y2,
                                        int radius, ApexTheme theme) {
        if (x2 - x1 <= radius * 2 + 4 || theme.specularAlpha() <= 0) return;
        g.fillGradient(x1 + radius + 2, y1 + 1, x2 - radius - 2,
                Math.min(y2 - 1, y1 + Math.max(2, (y2 - y1) / 4)),
                withAlpha(theme.specularColor(), theme.specularAlpha()),
                withAlpha(theme.specularColor(), 0));
    }

    public static void drawButton(GuiGraphics g, Font font, int x, int y, int w, int h,
                                  String label, boolean enabled, boolean hovered, boolean selected) {
        ApexTheme theme = ApexTheme.current();
        drawGlassSurfaceForTheme(g, x, y, x + w, y + h, theme.cornerRadius(),
                theme.surfaceColor(), selected ? 82 : hovered ? 62 : 34,
                selected ? 72 : hovered ? 48 : 22, VisualSettings.accentColor, VisualSettings.themeIndex);
        int color = enabled ? theme.textPrimary() : theme.textMuted();
        String display = font.width(label) > w - 12
                ? font.plainSubstrByWidth(label, Math.max(1, w - 12)) : label;
        g.drawString(font, display, x + (w - font.width(display)) / 2,
                y + (h - font.lineHeight) / 2 + 1, color, true);
    }

    public static void drawTab(GuiGraphics g, Font font, int x, int y, int w, int h,
                               String label, boolean active, boolean hovered) {
        drawGlassSurfaceForTheme(g, x, y, x + w, y + h, themeRadius(),
                ApexTheme.current().surfaceColor(), active ? 82 : hovered ? 60 : 32,
                active ? 72 : 24, VisualSettings.accentColor, VisualSettings.themeIndex);
        ApexTheme t = ApexTheme.current();
        if (active) {
            drawRounded(g, x + 8, y + 1, x + w - 8, y + 2, 1, withAlpha(VisualSettings.accentColor, 220));
            drawRounded(g, x + 8, y + h - 2, x + w - 8, y + h - 1, 1, withAlpha(VisualSettings.accentColor, 170));
        }
        String display = font.width(label) > w - 12 ? font.plainSubstrByWidth(label, w - 12) : label;
        g.drawString(font, display, x + (w - font.width(display)) / 2,
                y + (h - font.lineHeight) / 2, active ? t.textPrimary() : t.textSecondary(), true);
    }

    public static int themeRadius() { return ApexTheme.current().cornerRadius(); }

    public static void drawToggle(GuiGraphics g, int x, int y, int w, int h, float progress) {
        ApexTheme t = ApexTheme.current();
        float amount = Math.max(0.0f, Math.min(1.0f, progress));
        int track = blendRgb(t.toggleOff(), t.toggleOn(), amount);
        drawRounded(g, x, y + 1, x + w, y + h + 1, h / 2,
                withAlpha(t.outerShadowColor(), Math.max(28, t.outerShadowAlpha() / 2)));
        drawRounded(g, x, y, x + w, y + h, h / 2, track);
        if (t.specularAlpha() > 0) drawRounded(g, x + 1, y + 1, x + w - 1, y + 2,
                Math.max(1, h / 3), withAlpha(t.specularColor(), Math.min(75, t.specularAlpha() / 2)));
        int knob = Math.max(8, h - 6);
        int knobX = x + 3 + Math.round((w - knob - 6) * amount);
        drawRounded(g, knobX, y + 3, knobX + knob, y + 3 + knob, knob / 2,
                withAlpha(t.outerShadowColor(), 90));
        drawRounded(g, knobX, y + 2, knobX + knob, y + 2 + knob, knob / 2, t.sliderKnob());
        drawRounded(g, knobX + 2, y + 3, knobX + knob - 2, y + 5, 1,
                withAlpha(t.specularColor(), 120));
    }

    public static void drawSwitch(GuiGraphics g, int x, int y, int w, int h, float progress) {
        drawToggle(g, x, y, w, h, progress);
    }

    public static void drawPill(GuiGraphics g, Font font, int x, int y, int w, int h,
                                String label, boolean active, int accentColor) {
        drawButton(g, font, x, y, w, h, label, true, false, active);
    }

    public static void drawSlider(GuiGraphics g, Font font, String label,
                                  int x, int y, int w, int h, double value, double min, double max,
                                  int accentColor, boolean enabled, boolean hovered) {
        ApexTheme t = ApexTheme.current();
        drawGlassSurface(g, x, y, x + w, y + h, t.cornerRadius(),
                t.surfaceColor(), hovered ? 66 : 34, hovered ? 46 : 18, accentColor);
        String formatted = String.format(java.util.Locale.ROOT, max - min <= 2.5 ? "%.2f" : "%.0f", value);
        String shown = font.width(label) > w - font.width(formatted) - 24
                ? font.plainSubstrByWidth(label, Math.max(1, w - font.width(formatted) - 24)) : label;
        g.drawString(font, shown, x + 8, y + 4, enabled ? t.textPrimary() : t.textMuted(), true);
        g.drawString(font, formatted, x + w - font.width(formatted) - 8, y + 4,
                t.textSecondary(), true);
        int trackX = x + 9, trackRight = x + w - 9, trackY = y + h - 7;
        int trackW = Math.max(1, trackRight - trackX);
        double amount = Math.max(0.0, Math.min(1.0,
                (value - min) / Math.max(0.000001, max - min)));
        int knobX = trackX + (int) Math.round(trackW * amount);
        drawRounded(g, trackX, trackY, trackRight, trackY + 3, 2, t.sliderTrack());
        drawRounded(g, trackX, trackY, knobX, trackY + 3, 2, t.sliderFill());
        drawRounded(g, knobX - 4, trackY - 4, knobX + 5, trackY + 5, 5,
                hovered ? t.textPrimary() : t.sliderKnob());
    }

    public static void drawCard(GuiGraphics g, int x, int y, int w, int h,
                                boolean hovered, boolean selected) {
        ApexTheme t = ApexTheme.current();
        drawGlassSurfaceForTheme(g, x, y, x + w, y + h, t.cornerRadius(), t.surfaceColor(),
                selected ? 82 : hovered ? 62 : 34, selected ? 72 : 24,
                VisualSettings.accentColor, VisualSettings.themeIndex);
    }

    public static void drawRadialSegment(GuiGraphics g, int cx, int cy, int[][] spans,
                                         int themeIndex, int accent, int secondary,
                                         float hover, boolean selected) {
        ApexTheme t = ApexTheme.at(themeIndex);
        float emphasis = selected ? 1.0f : Math.max(0.0f, Math.min(1.0f, hover));
        for (int[] span : spans) {
            float vertical = (span[1] + 120.0f) / 240.0f;
            int base = blendRgb(t.radialIdle(), t.radialSelected(), emphasis);
            if (themeIndex == 0 || themeIndex == 1 || themeIndex == 2
                    || themeIndex == 8 || themeIndex == 9) {
                base = blendRgb(accent, secondary, Math.max(0.0f, Math.min(1.0f, vertical)));
                base = blendRgb(t.radialIdle(), base, selected ? 0.74f : 0.28f + hover * 0.25f);
            }
            int alpha = selected ? 224 : Math.round(145 + hover * 54);
            g.fill(cx + span[0], cy + span[1], cx + span[2], cy + span[1] + 1,
                    withAlpha(base, alpha));
        }
    }

    public static void drawSwatch(GuiGraphics g, int x, int y, int w, int h,
                                  int color, boolean selected, boolean hovered) {
        ApexTheme t = ApexTheme.current();
        int outline = selected ? VisualSettings.accentColor : t.borderColor();
        int outlineAlpha = selected ? 235 : hovered ? 160 : Math.max(55, t.borderWidth() * 70);
        if (selected || hovered) drawRounded(g, x - 2, y - 2, x + w + 2, y + h + 2,
                Math.min(t.cornerRadius(), 7), withAlpha(outline, outlineAlpha));
        drawRounded(g, x, y, x + w, y + h, Math.min(t.cornerRadius(), 5), color);
        if (selected) drawRounded(g, x + w / 2 - 3, y + h / 2 - 1,
                x + w / 2 + 3, y + h / 2 + 1, 1, t.sliderKnob());
    }

    public static void drawScrollbar(GuiGraphics g, int x, int top, int bottom,
                                     int viewportHeight, int contentHeight, int scroll, int accentColor) {
        ApexTheme t = ApexTheme.current();
        int trackHeight = Math.max(1, bottom - top);
        if (contentHeight <= viewportHeight || contentHeight <= 0) return;
        int thumbHeight = Math.max(24, Math.min(trackHeight,
                Math.round(trackHeight * (viewportHeight / (float) contentHeight))));
        int travel = Math.max(0, trackHeight - thumbHeight);
        int maxScroll = Math.max(1, contentHeight - viewportHeight);
        int thumbY = top + Math.round(travel * (scroll / (float) maxScroll));
        drawRounded(g, x, top, x + 2, bottom, 1, withAlpha(t.sliderTrack(), 150));
        drawRounded(g, x - 1, thumbY, x + 3, thumbY + thumbHeight, 2, t.sliderFill());
    }

    public static void drawFrostedOverlay(GuiGraphics g, int x1, int y1, int x2, int y2,
                                          float opacity, int accentColor) {
        float k = Math.max(0.0f, Math.min(1.0f, opacity));
        if (x2 <= x1 || y2 <= y1 || k <= 0.001f) return;
        ApexTheme t = ApexTheme.current();
        int width = x2 - x1, height = y2 - y1;
        int radius = Math.min(t.cornerRadius(), Math.min(width / 2, height / 2));
        drawRounded(g, x1, y1, x2, y2, radius, withAlpha(t.surfaceColor(), Math.round(t.surfaceAlpha() * k)));
        int sheenBottom = Math.min(y2 - 1, y1 + Math.max(2, height / 2));
        if (x2 - x1 > 2 && sheenBottom > y1 + 1) {
            g.fillGradient(x1 + 1, y1 + 1, x2 - 1, sheenBottom,
                    withAlpha(t.specularColor(), Math.round(t.specularAlpha() * k)), 0x00FFFFFF);
        }
        g.fill(x1, y1, x2, Math.min(y2, y1 + 1),
                withAlpha(t.borderColor(), Math.round(t.borderWidth() > 0 ? 160 * k : 0)));
        if (height > 3) g.fill(x1, y1 + 2, Math.min(x2, x1 + 2), y2 - 1,
                withAlpha(accentColor, Math.round(82.0f * k)));
    }

    public static void drawRounded(GuiGraphics g, int x1, int y1, int x2, int y2, int radius, int color) {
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
