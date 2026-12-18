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
        if (x2 - x1 < 4 || y2 - y1 < 4) return;
        if (VisualSettings.liquidGlassEnabled && x2 - x1 >= 150 && y2 - y1 >= 34
                && ApexLiquidGlass.draw(g, x1, y1, x2, y2, VisualSettings.liquidGlassStrength)) {
            return;
        }
        // Match the supplied frosted reference: dense fills are softened so the world
        // remains visible through the panel instead of becoming a solid color block.
        int fillAlpha = (fill >>> 24) & 255;
        if (fillAlpha >= 0xA0) {
            fill = (Math.round(fillAlpha * 0.46f) << 24) | (fill & 0x00FFFFFF);
        }
        drawRounded(g, x1, y1, x2, y2, radius, withAlpha(0xFFB9D9EF, rimAlpha));
        drawRounded(g, x1 + 1, y1 + 1, x2 - 1, y2 - 1,
                Math.max(0, radius - 1), fill);
        if (x2 - x1 > radius * 2 + 4) {
            int sheenHeight = Math.min(Math.max(3, (y2 - y1) / 3), 26);
            g.fillGradient(x1 + radius + 2, y1 + 1, x2 - radius - 2, y1 + sheenHeight,
                    withAlpha(0xFFFFFFFF, Math.min(58, highlightAlpha + 12)), 0x00FFFFFF);
            g.fill(x1 + radius + 2, y1 + 1, x2 - radius - 2, y1 + 2,
                    withAlpha(0xFFFFFFFF, highlightAlpha));
            g.fill(x1 + radius + 2, y2 - 1, x2 - radius - 2, y2,
                    withAlpha(0xFFFFFFFF, Math.max(8, highlightAlpha / 3)));
        }
        if (y2 - y1 > 10) {
            g.fill(x1 + 1, y1 + radius + 2, x1 + 2, y2 - radius - 2,
                    withAlpha(accentColor, Math.max(8, rimAlpha / 3)));
        }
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

    public static void drawPill(GuiGraphics g, Font font, int x, int y, int w, int h,
                                String label, boolean active, int accentColor) {
        drawGlassSurface(g, x, y, x + w, y + h, 6,
                active ? 0x9B2A6375 : 0x79314459,
                active ? 65 : 34, active ? 45 : 18, accentColor);
        g.drawString(font, label, x + (w - font.width(label)) / 2,
                y + (h - font.lineHeight) / 2 + 1,
                active ? 0xFFF1FAFF : 0xFF9AACC0, false);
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
                x + 8, y + 4, enabled ? 0xFFDCE8F4 : 0xFF71839A, false);
        g.drawString(font, formatted, x + w - font.width(formatted) - 8,
                y + 4, accentColor, false);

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
