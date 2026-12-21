package com.apex.client.gui;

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

    public static void drawTextScaled(GuiGraphics g, Font font, String text,
                                       int x, int y, float scale, int color, ApexTheme theme) {
        float safeScale = Math.max(0.75f, Math.min(1.8f, scale));
        g.pose().pushMatrix();
        g.pose().translate(x, y);
        g.pose().scale(safeScale, safeScale);
        drawText(g, font, text, 0, 0, color, theme);
        g.pose().popMatrix();
    }

    public static void drawText(GuiGraphics g, Font font, String text, int x, int y,
                                int color, ApexTheme theme) {
        if (text == null || text.isEmpty()) return;
        int width = font.width(text);
        float textScale = switch (VisualSettings.textSizeMode) {
            case 0 -> 1.15f;
            case 2 -> 1.45f;
            default -> 1.30f;
        };
        g.pose().pushMatrix();
        g.pose().translate(x, y);
        g.pose().scale(textScale, textScale);
        int backingAlpha = theme.textBackingAlpha();
        if (backingAlpha > 0) {
            drawRounded(g, -ApexUiMetrics.TEXT_BACKING_PAD_X, -ApexUiMetrics.TEXT_BACKING_PAD_Y,
                    font.width(text) + ApexUiMetrics.TEXT_BACKING_PAD_X,
                    font.lineHeight + ApexUiMetrics.TEXT_BACKING_PAD_Y,
                    Math.min(4, theme.cornerRadius()),
                    withAlpha(theme.textBackingColor(), backingAlpha));
        }
        g.drawString(font, text, 0, 0, color, false);
        g.pose().popMatrix();
        warnIfLowContrast(text, color, theme);
    }

    public static void drawText(GuiGraphics g, Font font, Component text, int x, int y,
                                int color, ApexTheme theme) {
        if (text != null) drawText(g, font, text.getString(), x, y, color, theme);
    }

    /** Logs each theme/text pair once when worst-case backing contrast falls below WCAG AA. */
    private static void warnIfLowContrast(String text, int foreground, ApexTheme theme) {
        int backingAlpha = theme.textBackingAlpha();
        // Frosted Glass uses a panel-wide 32% milky haze over a nearly opaque blurred snapshot;
        // model that material in the diagnostic without drawing per-label chips.
        int backing = backingAlpha > 0 ? theme.textBackingColor() : theme.surfaceColor();
        int alpha = backingAlpha > 0 ? backingAlpha : 255;
        int overBlack = composite(backing, 0xFF000000, alpha);
        int overWhite = composite(backing, 0xFFFFFFFF, alpha);
        int foregroundAlpha = (foreground >>> 24) & 255;
        int foregroundOverBlack = composite(foreground, overBlack, foregroundAlpha);
        int foregroundOverWhite = composite(foreground, overWhite, foregroundAlpha);
        float contrast = Math.min(contrastRatio(foregroundOverBlack, overBlack),
                contrastRatio(foregroundOverWhite, overWhite));
        String key = theme.index() + "|" + text;
        if (contrast < 7.0f && CONTRAST_WARNED.add(key)) {
            System.err.println("[Apex][contrast] Soft UI text '" + text + "' contrast "
                    + String.format(java.util.Locale.ROOT, "%.2f:1", contrast)
                    + " (target 7:1).");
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

    /** All surfaces use the same raised/inset Soft Neumorphic treatment. */
    public static void drawSurface(GuiGraphics g, int x1, int y1, int x2, int y2,
                                   ApexTheme theme, int accent, int secondary,
                                   boolean hovered, boolean pressed, boolean selected) {
        drawSurface(g, x1, y1, x2, y2, theme, accent, secondary,
                hovered, pressed, selected, true);
    }

    public static void drawSurface(GuiGraphics g, int x1, int y1, int x2, int y2,
                                   ApexTheme theme, int accent, int secondary,
                                   boolean hovered, boolean pressed, boolean selected,
                                   boolean allowShadow) {
        int width = x2 - x1, height = y2 - y1;
        if (width < 2 || height < 2) return;
        ApexTheme activeTheme = ApexTheme.current();
        int radius = Math.max(0, Math.min(activeTheme.cornerRadius(),
                Math.min(width / 2, height / 2)));
        int depth = Math.max(0, Math.min(8, activeTheme.elevation()));
        int face = activeTheme.surfaceColor();

        if (selected) face = blendRgb(face, accent, 0.17f);
        else if (pressed) face = blendRgb(face, activeTheme.innerShadowColor(), 0.08f);
        else if (hovered) face = blendRgb(face, activeTheme.specularColor(), 0.055f);

        if (allowShadow && depth > 0 && !pressed && !selected) {
            int shadowAlpha = 28 + depth * 8;
            int spread = Math.max(1, depth / 2);
            drawSoftShadow(g, x1, y1, x2, y2, radius,
                    activeTheme.outerShadowColor(), shadowAlpha, spread, depth / 2, depth / 2);
            drawSoftShadow(g, x1, y1, x2, y2, radius,
                    activeTheme.specularColor(), Math.max(12, shadowAlpha - 12),
                    spread, -Math.max(1, depth / 2), -Math.max(1, depth / 2));
        }

        drawRounded(g, x1, y1, x2, y2, radius, face);
        if (selected || pressed) {
            drawInsetBevel(g, x1, y1, x2, y2, radius,
                    activeTheme.innerShadowColor(), activeTheme.specularColor());
        }
        if (selected) {
            // Solid accent marker is the only deliberate edge detail in the Soft style.
            int markerW = Math.min(3, Math.max(1, width / 24));
            drawRounded(g, x1, y1 + radius / 2, x1 + markerW, y2 - radius / 2,
                    Math.max(1, markerW), accent);
        }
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
        ApexTheme activeTheme = ApexTheme.current();
        int radius = Math.min(h / 2, activeTheme.cornerRadius());
        int knob = Math.max(8, h - 8);
        int travel = Math.max(0, w - knob - 8);
        int knobX = x + 4 + Math.round(travel * amount);
        int track = blendRgb(activeTheme.toggleOff(), VisualSettings.accentColor, amount * 0.55f);
        drawRounded(g, x, y, x + w, y + h, radius, track);
        drawInsetBevel(g, x, y, x + w, y + h, radius,
                activeTheme.innerShadowColor(), activeTheme.specularColor());
        drawSoftShadow(g, knobX, y + 3, knobX + knob, y + h - 3,
                knob / 2, activeTheme.outerShadowColor(), 58, Math.max(1, activeTheme.elevation() / 2));
        drawRounded(g, knobX, y + 3, knobX + knob, y + h - 3,
                knob / 2, activeTheme.specularColor());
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
        drawText(g, font, shown, x + 12, y + 5,
                enabled ? theme.textPrimary() : theme.textDisabled(), theme);
        drawText(g, font, formatted, x + w - valueWidth - 12, y + 5,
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
        int previousLeft = 0, previousRight = 0, previousY = Integer.MIN_VALUE;
        for (int[] span : spans) {
            int x0 = cx + span[0], x1 = cx + span[2], y = cy + span[1];
            float vertical = Math.max(0.0f, Math.min(1.0f, (span[1] + 142.0f) / 284.0f));
            int material = blendRgb(theme.radialIdle(), theme.radialSelected(), selected ? 1.0f : 0.0f);
            int spectral = blendRgb(accent, secondary, vertical);
            float blend = switch (index) {
                case 5 -> 0.0f;
                case 8 -> 0.08f;
                case 4, 9 -> 0.22f;
                default -> selected ? 0.44f : 0.12f;
            };
            int color = blendRgb(material, spectral, blend);
            if (hover > 0.01f && !selected) color = blendRgb(color, theme.hoverFill(), 0.26f * hover);
            if (index == 3) {
                g.fill(x0, y, x1, y + 1, withAlpha(color, selected ? 246 : 212));
                g.fill(x0 + 2, y, x1 - 2, y + 1,
                        withAlpha(blendRgb(color, 0xFFFFFFFF, 0.10f), selected ? 205 : 160));
                if (selected) g.fill(x0 + 4, y + 1, x1 - 4, y + 2, withAlpha(theme.innerShadowColor(), 70));
            } else if (index == 4) {
                g.fill(x0, y, x1, y + 1, withAlpha(color, selected ? 248 : 224));
                if ((span[1] % 6) == 0) g.fill(x0 + 3, y, x1 - 3, y + 1, withAlpha(theme.specularColor(), 44));
            } else if (index == 6) {
                g.fill(x0, y, x1, y + 1, withAlpha(color, selected ? 246 : 218));
                if (selected) g.fill(x0 + 5, y, x1 - 5, y + 1, withAlpha(accent, 68));
            } else {
                g.fill(x0, y, x1, y + 1, withAlpha(color, selected ? 232 : Math.round(145 + hover * 48)));
            }
            // Soft fractional edge pixels reduce the scanline staircase.
            if (previousY != Integer.MIN_VALUE && y == previousY + 1) {
                if (x0 != previousLeft) {
                    int edgeX = Math.min(x0, previousLeft);
                    g.fill(edgeX, y, edgeX + 1, y + 1, withAlpha(color, 118));
                }
                if (x1 != previousRight) {
                    int edgeX = Math.max(x1, previousRight) - 1;
                    g.fill(edgeX, y, edgeX + 1, y + 1, withAlpha(color, 118));
                }
            }
            previousLeft = x0;
            previousRight = x1;
            previousY = y;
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

    /** Legacy name retained for editor callers; it draws a normal Soft surface with no blur. */
    public static void drawFrostedOverlay(GuiGraphics g, int x1, int y1, int x2, int y2,
                                          float opacity, int accentColor) {
        float amount = Math.max(0.0f, Math.min(1.0f, opacity));
        if (x2 <= x1 || y2 <= y1 || amount <= 0.001f) return;
        int alpha = Math.round(255.0f * amount);
        int color = withAlpha(ApexTheme.current().surfaceColor(), alpha);
        drawRounded(g, x1, y1, x2, y2, ApexTheme.current().cornerRadius(), color);
    }

    private static void drawSoftShadow(GuiGraphics g, int x1, int y1, int x2, int y2,
                                        int radius, int color, int alpha, int spread) {
        drawSoftShadow(g, x1, y1, x2, y2, radius, color, alpha, spread, 1, 2);
    }

    private static void drawSoftShadow(GuiGraphics g, int x1, int y1, int x2, int y2,
                                       int radius, int color, int alpha, int spread,
                                       int offsetX, int offsetY) {
        for (int layer = spread; layer >= 1; layer--) {
            int inset = layer;
            int layerAlpha = Math.max(0, Math.round(alpha * (spread - layer + 1) / (float) (spread * spread)));
            drawRounded(g, x1 + offsetX - inset, y1 + offsetY - inset,
                    x2 + offsetX + inset, y2 + offsetY + inset,
                    radius + inset, withAlpha(color, layerAlpha));
        }
    }

    private static void drawInsetBevel(GuiGraphics g, int x1, int y1, int x2, int y2,
                                       int radius, int shadow, int highlight) {
        for (int layer = 0; layer < 3; layer++) {
            int alpha = 54 - layer * 13;
            drawRounded(g, x1 + layer, y1 + layer, x2 - layer, y1 + layer + 1,
                    Math.max(1, radius - layer), withAlpha(highlight, alpha));
            drawRounded(g, x1 + layer, y2 - layer - 1, x2 - layer, y2 - layer,
                    Math.max(1, radius - layer), withAlpha(shadow, alpha));
            drawRounded(g, x1 + layer, y1 + layer, x1 + layer + 1, y2 - layer,
                    Math.max(1, radius - layer), withAlpha(highlight, alpha / 2));
            drawRounded(g, x2 - layer - 1, y1 + layer, x2 - layer, y2 - layer,
                    Math.max(1, radius - layer), withAlpha(shadow, alpha / 2));
        }
    }

    private static void drawAuroraBlob(GuiGraphics g, float cx, float cy, float rx, float ry,
                                       int color, int alpha) {
        int layers = 8;
        for (int layer = layers; layer >= 1; layer--) {
            float t = layer / (float) layers;
            int halfW = Math.max(1, Math.round(rx * t));
            int halfH = Math.max(1, Math.round(ry * t));
            int a = Math.round(alpha * (1.0f - t) * 0.28f);
            drawEllipse(g, Math.round(cx), Math.round(cy), halfW, halfH, withAlpha(color, a));
        }
    }

    private static void drawEllipse(GuiGraphics g, int cx, int cy, int rx, int ry, int color) {
        for (int row = -ry; row <= ry; row++) {
            float normalized = row / (float) Math.max(1, ry);
            float curve = (float) Math.sqrt(Math.max(0.0f, 1.0f - normalized * normalized));
            int half = Math.round(rx * curve);
            if (half > 0) g.fill(cx - half, cy + row, cx + half + 1, cy + row + 1, color);
        }
    }

    private static void drawRing(GuiGraphics g, int cx, int cy, int radius, int color) {
        int segments = 48;
        for (int i = 0; i < segments; i++) {
            double angle = Math.PI * 2.0 * i / segments;
            int px = cx + (int) Math.round(Math.cos(angle) * radius);
            int py = cy + (int) Math.round(Math.sin(angle) * radius);
            g.fill(px - 1, py - 1, px + 1, py + 1, color);
        }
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
        int rgb = color & 0x00FFFFFF;
        int baseAlpha = color >>> 24;
        for (int row = 0; row < r; row++) {
            double dy = r - row - 0.5;
            double exact = r - Math.sqrt(Math.max(0.0, r * r - dy * dy));
            int inset = (int) Math.floor(exact);
            int edgeAlpha = Math.round(baseAlpha * (float) Math.max(0.0, Math.min(1.0, 1.0 - (exact - inset))));
            int edge = (edgeAlpha << 24) | rgb;
            g.fill(x1 + inset + 1, y1 + row, x2 - inset - 1, y1 + row + 1, color);
            g.fill(x1 + inset, y1 + row, x1 + inset + 1, y1 + row + 1, edge);
            g.fill(x2 - inset - 1, y1 + row, x2 - inset, y1 + row + 1, edge);
            g.fill(x1 + inset + 1, y2 - row - 1, x2 - inset - 1, y2 - row, color);
            g.fill(x1 + inset, y2 - row - 1, x1 + inset + 1, y2 - row, edge);
            g.fill(x2 - inset - 1, y2 - row - 1, x2 - inset, y2 - row, edge);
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
