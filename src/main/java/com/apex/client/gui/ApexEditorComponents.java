package com.apex.client.gui;

import com.apex.client.ApexLiquidGlass;
import com.apex.client.VisualSettings;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;

/** Small shared visual component library for APEX's live editors. */
public final class ApexEditorComponents {
    private ApexEditorComponents() {}

    public static void drawGlassSurface(GuiGraphics g, int x1, int y1, int x2, int y2,
                                        int radius, int fill, int rimAlpha, int highlightAlpha,
                                        int accentColor) {
        drawGlassSurfaceForTheme(g, x1, y1, x2, y2, radius, fill,
                rimAlpha, highlightAlpha, accentColor, VisualSettings.themeIndex);
    }

    /** Draws a surface using an explicit material; used for live theme previews. */
    public static void drawGlassSurfaceForTheme(GuiGraphics g, int x1, int y1, int x2, int y2,
                                                int radius, int fill, int rimAlpha,
                                                int highlightAlpha, int accentColor, int theme) {
        if (x2 - x1 < 4 || y2 - y1 < 4) return;
        int w = x2 - x1;
        int h = y2 - y1;
        int r = Math.max(0, Math.min(radius, Math.min(w / 2, h / 2)));
        switch (Math.floorMod(theme, 10)) {
            case 0 -> {
                if (VisualSettings.liquidGlassEnabled && w >= 150 && h >= 34
                        && ApexLiquidGlass.draw(g, x1, y1, x2, y2,
                        VisualSettings.liquidGlassStrength)) return;
                drawRounded(g, x1 + 1, y1 + 3, x2 + 1, y2 + 3, r, 0x80000000);
                drawRounded(g, x1, y1, x2, y2, r, 0xE90B1828);
                drawTopRim(g, x1, y1, x2, y2, r, 70, accentColor);
                drawRounded(g, x1 + 1, y1 + 1, x2 - 1, y2 - 1, Math.max(0, r - 1), 0x280E2033);
            }
            case 1 -> {
                drawRounded(g, x1 + 1, y1 + 2, x2 + 1, y2 + 2, r, 0x78040B16);
                drawRounded(g, x1, y1, x2, y2, r, 0xE5233449);
                if (w > 2 * r + 4) g.fillGradient(x1 + r + 2, y1 + 1,
                        x2 - r - 2, y1 + Math.max(2, h / 2), 0x36FFFFFF, 0x00101B2C);
                drawTopRim(g, x1, y1, x2, y2, r, 46, accentColor);
            }
            case 2 -> {
                drawRounded(g, x1 + 2, y1 + 3, x2 + 2, y2 + 3, r, 0x62030A14);
                drawRounded(g, x1, y1, x2, y2, r, 0xD42A4964);
                if (w > 2 * r + 4) g.fillGradient(x1 + r + 1, y1 + 1,
                        x2 - r - 1, y1 + Math.max(2, h / 2), 0x42C8E9FF, 0x0013233A);
                drawRounded(g, x1 + 1, y1 + 1, x2 - 1, y2 - 1, Math.max(0, r - 1), 0x1BFFFFFF);
                drawTopRim(g, x1, y1, x2, y2, r, 76, accentColor);
            }
            case 3 -> {
                drawRounded(g, x1 + 3, y1 + 4, x2 + 3, y2 + 4, r, 0x90000610);
                drawRounded(g, x1 - 1, y1 - 1, x2 - 1, y2 - 1, r, 0x38DCEBFF);
                drawRounded(g, x1, y1, x2, y2, r, 0xFF29394F);
                drawRounded(g, x1 + 2, y1 + 2, x2 - 2, y2 - 2, Math.max(0, r - 2), 0x18202C40);
                if (w > 18) g.fill(x1 + r, y1 + 2, x2 - r, y1 + 3, 0x35FFFFFF);
            }
            case 4 -> {
                drawRounded(g, x1 + 1, y1 + 3, x2 + 1, y2 + 3, r, 0x95000000);
                drawRounded(g, x1, y1, x2, y2, r, 0xFF302A27);
                if (w > 2 * r + 4) g.fillGradient(x1 + r + 1, y1 + 1,
                        x2 - r - 1, y2 - 1, 0xFF665447, 0xFF302925);
                drawRounded(g, x1 + 1, y1 + 1, x2 - 1, y1 + 2, Math.min(r, 2), 0xA9FFE4C5);
                drawRounded(g, x1 + 2, y2 - 3, x2 - 2, y2 - 1, Math.min(r, 2), 0x880A0908);
            }
            case 5 -> {
                drawRounded(g, x1, y1, x2, y2, Math.min(2, r), 0xFF172B3D);
                drawRounded(g, x1, y1, x1 + Math.min(3, w), y2, 1, withAlpha(accentColor, 225));
                if (h > 3) g.fill(x1 + 3, y1, x2 - 2, y1 + 1, 0xFF3C5065);
            }
            case 6 -> {
                drawRounded(g, x1 + 1, y1 + 3, x2 + 1, y2 + 3, r, 0x88000612);
                drawRounded(g, x1, y1, x2, y2, r, 0xFF213B59);
                drawRounded(g, x1 + 1, y1 + 1, x2 - 1, y1 + 2, Math.min(r, 2), 0x5BFFFFFF);
                drawRounded(g, x1 + 1, y1 + 1, x1 + Math.min(3, w - 1), y2 - 1, 1,
                        withAlpha(accentColor, 230));
            }
            case 7 -> {
                drawRounded(g, x1 + 3, y1 + 5, x2 + 3, y2 + 5, r + 2, 0x78060A16);
                drawRounded(g, x1 + 1, y1 + 2, x2 + 1, y2 + 2, r + 1, 0x5EFFFFFF);
                drawRounded(g, x1, y1, x2, y2, r + 1, 0xFF514259);
                if (w > 2 * r + 4) g.fillGradient(x1 + r + 2, y1 + 1,
                        x2 - r - 2, y1 + Math.max(2, h / 2), 0x48FFD9ED, 0x002D2438);
                drawTopRim(g, x1, y1, x2, y2, r, 62, accentColor);
            }
            case 8 -> {
                drawRounded(g, x1 + 1, y1 + 3, x2 + 1, y2 + 3, r, 0x80030A19);
                drawRounded(g, x1, y1, x2, y2, r, 0xF0131D39);
                int strip = Math.max(2, Math.min(8, h / 5));
                g.fillGradient(x1 + r, y1 + 1, x2 - r, y1 + strip,
                        withAlpha(VisualSettings.secondaryColor, 92),
                        withAlpha(VisualSettings.accentColor, 42));
                if (h > 8) g.fill(x1 + 2, y1 + h / 2, x2 - 2, y1 + h / 2 + 1, 0x28A7F5E8);
                drawTopRim(g, x1, y1, x2, y2, r, 64, accentColor);
            }
            case 9 -> {
                drawRounded(g, x1 + 1, y1 + 3, x2 + 1, y2 + 3, r, 0x85020A17);
                drawRounded(g, x1, y1, x2, y2, r, 0xF0122A43);
                int bandY = y1 + Math.max(2, h / 4);
                g.fillGradient(x1 + r, bandY, x2 - r, Math.min(y2 - 1, bandY + Math.max(3, h / 5)),
                        0x5DFF7DDC, 0x4D69DFFF);
                if (h > 5) g.fill(x1 + r, y2 - 3, x2 - r, y2 - 2, 0x8B63E9FA);
                drawTopRim(g, x1, y1, x2, y2, r, 72, accentColor);
            }
            default -> drawRounded(g, x1, y1, x2, y2, r, withAlpha(fill, Math.max(220, (fill >>> 24) & 255)));
        }
    }

    private static void drawTopRim(GuiGraphics g, int x1, int y1, int x2, int y2,
                                   int radius, int alpha, int accentColor) {
        if (x2 - x1 > radius * 2 + 4 && y2 - y1 > 4) {
            g.fillGradient(x1 + radius + 2, y1 + 1, x2 - radius - 2,
                    Math.min(y2 - 1, y1 + Math.max(2, (y2 - y1) / 3)),
                    withAlpha(0xFFFFFFFF, Math.min(66, alpha)), 0x00FFFFFF);
            g.fill(x1 + radius + 2, y1, x2 - radius - 2, y1 + 1,
                    withAlpha(0xFFFFFFFF, alpha));
        }
        if (y2 - y1 > 10) g.fill(x1, y1 + radius + 2, Math.min(x2, x1 + 1),
                y2 - radius - 2, withAlpha(accentColor, Math.max(18, alpha / 3)));
    }

    private static int blendRgb(int from, int to, float amount) {
        float t = Math.max(0.0f, Math.min(1.0f, amount));
        int red = Math.round(((from >>> 16) & 255) * (1.0f - t) + ((to >>> 16) & 255) * t);
        int green = Math.round(((from >>> 8) & 255) * (1.0f - t) + ((to >>> 8) & 255) * t);
        int blue = Math.round((from & 255) * (1.0f - t) + (to & 255) * t);
        return 0xFF000000 | (red << 16) | (green << 8) | blue;
    }

    /**
     * Compact frosted overlay surface adapted from the supplied glass-overlay HUD.
     * The opacity parameter remains tied to each widget's own background-opacity setting.
     */
    public static void drawFrostedOverlay(GuiGraphics g, int x1, int y1, int x2, int y2,
                                          float opacity, int accentColor) {
        float k = Math.max(0.0f, Math.min(1.0f, opacity));
        if (x2 <= x1 || y2 <= y1 || k <= 0.001f) return;

        int width = x2 - x1;
        int height = y2 - y1;
        int radius = Math.min(3, Math.min(width / 2, height / 2));
        drawRounded(g, x1, y1, x2, y2, radius,
                withAlpha(0xFF0C1626, Math.round(120.0f * k)));
        int sheenBottom = Math.min(y2 - 1, y1 + Math.max(2, height / 2));
        if (x2 - x1 > 2 && sheenBottom > y1 + 1) {
            g.fillGradient(x1 + 1, y1 + 1, x2 - 1, sheenBottom,
                    withAlpha(0xFFFFFFFF, Math.round(40.0f * k)), 0x00FFFFFF);
        }
        g.fill(x1, y1, x2, Math.min(y2, y1 + 1),
                withAlpha(0xFFFFFFFF, Math.round(100.0f * k)));
        g.fill(x1, Math.max(y1, y2 - 1), x2, y2,
                withAlpha(0xFFFFFFFF, Math.round(26.0f * k)));
        if (height > 3) {
            g.fill(x1, y1 + 2, Math.min(x2, x1 + 2), y2 - 1,
                    withAlpha(accentColor, Math.round(82.0f * k)));
        }
    }

    public static void drawSwitch(GuiGraphics g, int x, int y, int w, int h,
                                  float progress) {
        float t = Math.max(0.0f, Math.min(1.0f, progress));
        int track = blendRgb(0xFF606E80, 0xFF32C77A, t);
        drawRounded(g, x, y + 1, x + w, y + h + 1, h / 2, 0x65000000);
        drawRounded(g, x, y, x + w, y + h, h / 2, track);
        drawRounded(g, x + 1, y + 1, x + w - 1, y + h - 1, h / 2,
                withAlpha(0xFFFFFFFF, Math.round(22 + 18 * t)));
        int knob = Math.max(8, h - 6);
        int knobX = x + 3 + Math.round((w - knob - 6) * t);
        drawRounded(g, knobX, y + 3, knobX + knob, y + 3 + knob, knob / 2, 0x66000000);
        drawRounded(g, knobX, y + 2, knobX + knob, y + 2 + knob, knob / 2, 0xFFF7FAFF);
        drawRounded(g, knobX + 2, y + 3, knobX + knob - 2, y + 5, 1, 0xFFE8F1F8);
    }

    public static void drawPill(GuiGraphics g, Font font, int x, int y, int w, int h,
                                String label, boolean active, int accentColor) {
        drawGlassSurface(g, x, y, x + w, y + h, 6,
                active ? 0x9B2A6375 : 0x79314459,
                active ? 65 : 34, active ? 45 : 18, accentColor);
        g.drawString(font, label, x + (w - font.width(label)) / 2,
                y + (h - font.lineHeight) / 2 + 1,
                active ? 0xFFF1FAFF : 0xFFCAD6E4, true);
    }

    public static void drawSlider(GuiGraphics g, Font font, String label,
                                  int x, int y, int w, int h,
                                  double value, double min, double max,
                                  int accentColor, boolean enabled, boolean hovered) {
        drawGlassSurface(g, x, y, x + w, y + h, 6,
                hovered ? 0x86324D66 : 0x6C182A3C,
                hovered ? 52 : 30, hovered ? 35 : 18, accentColor);

        String formatted = String.format(java.util.Locale.ROOT,
                max - min <= 2.5 ? "%.2f" : "%.0f", value);
        g.drawString(font, label.toUpperCase(java.util.Locale.ROOT),
                x + 8, y + 4, enabled ? 0xFFDCE8F4 : 0xFFB7C7D8, true);
        g.drawString(font, formatted, x + w - font.width(formatted) - 8,
                y + 4, accentColor, true);

        int trackX = x + 9;
        int trackRight = x + w - 9;
        int trackY = y + h - 7;
        int trackWidth = Math.max(1, trackRight - trackX);
        double amount = Math.max(0.0, Math.min(1.0,
                (value - min) / Math.max(0.000001, max - min)));
        int knobX = trackX + (int) Math.round(trackWidth * amount);
        drawRounded(g, trackX, trackY, trackRight, trackY + 3, 2, 0xB63D526A);
        drawRounded(g, trackX, trackY, knobX, trackY + 3, 2,
                withAlpha(accentColor, enabled ? 235 : 90));
        drawRounded(g, knobX - 4, trackY - 4, knobX + 5, trackY + 5, 5,
                hovered ? 0xFFF7FBFF : 0xD9B6CEE2);
    }

    public static void drawScrollbar(GuiGraphics g, int x, int top, int bottom,
                                     int viewportHeight, int contentHeight, int scroll,
                                     int accentColor) {
        int trackHeight = Math.max(1, bottom - top);
        if (contentHeight <= viewportHeight || contentHeight <= 0) return;
        int thumbHeight = Math.max(24, Math.min(trackHeight,
                Math.round(trackHeight * (viewportHeight / (float) contentHeight))));
        int travel = Math.max(0, trackHeight - thumbHeight);
        int maxScroll = Math.max(1, contentHeight - viewportHeight);
        int thumbY = top + Math.round(travel * (scroll / (float) maxScroll));
        g.fill(x, top, x + 2, bottom, 0x553D5065);
        drawRounded(g, x - 1, thumbY, x + 3, thumbY + thumbHeight, 2,
                withAlpha(accentColor, 210));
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
}
