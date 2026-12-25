package com.apex.client.gui;

import com.apex.client.VisualSettings;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Shared, theme-parameterized primitives for the main APEX UI and both live editors. */
public final class ApexEditorComponents {
    private static final Logger LOGGER = LoggerFactory.getLogger(ApexEditorComponents.class);
    private static final AtomicBoolean NULL_FONT_RECOVERY_LOGGED = new AtomicBoolean();
    private static final Set<String> CONTRAST_CHECKED = ConcurrentHashMap.newKeySet();
    private static final Set<String> CONTRAST_WARNED = ConcurrentHashMap.newKeySet();
    // Shared monotonic animation clock: only advances while the interface is being rendered.
    private static long sliderShineLastNanos;
    private static double sliderShineElapsedSeconds;

    private ApexEditorComponents() {}

    /**
     * Screen instances can retain a null font captured before Minecraft finishes
     * initializing its renderer. Prefer the caller's valid font, then recover from
     * the live client font. If neither exists, skip this text draw and log once.
     */
    private static Font resolveFont(Font supplied) {
        if (supplied != null) return supplied;

        Minecraft client = Minecraft.getInstance();
        Font liveFont = client == null ? null : client.font;
        if (liveFont != null) {
            if (NULL_FONT_RECOVERY_LOGGED.compareAndSet(false, true)) {
                LOGGER.warn("Apex GUI recovered a null screen font from Minecraft's live font renderer.");
            }
            return liveFont;
        }

        if (NULL_FONT_RECOVERY_LOGGED.compareAndSet(false, true)) {
            LOGGER.error("Apex GUI skipped text rendering because both the screen font and Minecraft's live font are unavailable.");
        }
        return null;
    }

    public static int primaryText() { return ApexTheme.current().textPrimary(); }
    public static int secondaryText() { return ApexTheme.current().textSecondary(); }
    public static int mutedText() { return ApexTheme.current().textMuted(); }

    public static void drawTextScaled(GuiGraphics g, Font font, String text,
                                       int x, int y, float scale, int color, ApexTheme theme) {
        if (text == null || text.isEmpty()) return;
        Font usableFont = resolveFont(font);
        if (usableFont == null) return;
        float safeScale = Math.max(0.75f, Math.min(1.8f, scale));
        g.pose().pushMatrix();
        g.pose().translate(x, y);
        g.pose().scale(safeScale, safeScale);
        drawText(g, usableFont, text, 0, 0, color, theme);
        g.pose().popMatrix();
    }

    public static void drawText(GuiGraphics g, Font font, String text, int x, int y,
                                int color, ApexTheme theme) {
        if (text == null || text.isEmpty()) return;
        Font usableFont = resolveFont(font);
        if (usableFont == null) return;
        int width = usableFont.width(text);
        int backingAlpha = theme.textBackingAlpha();
        if (backingAlpha > 0) {
            drawRounded(g, x - ApexUiMetrics.TEXT_BACKING_PAD_X, y - ApexUiMetrics.TEXT_BACKING_PAD_Y,
                    x + width + ApexUiMetrics.TEXT_BACKING_PAD_X,
                    y + usableFont.lineHeight + ApexUiMetrics.TEXT_BACKING_PAD_Y,
                    Math.min(4, theme.cornerRadius()),
                    withAlpha(theme.textBackingColor(), backingAlpha));
        }

        int outline = theme.textOutlineColor();
        if ((outline >>> 24) > 0) {
            g.drawString(usableFont, text, x - 1, y, outline, false);
            g.drawString(usableFont, text, x + 1, y, outline, false);
            g.drawString(usableFont, text, x, y - 1, outline, false);
            g.drawString(usableFont, text, x, y + 1, outline, false);
        } else {
            int shadow = theme.textShadowColor();
            if ((shadow >>> 24) > 0) g.drawString(usableFont, text, x + 1, y + 1, shadow, false);
        }
        g.drawString(usableFont, text, x, y, color, false);
        warnIfLowContrast(text, color, theme);
    }

    public static void drawText(GuiGraphics g, Font font, Component text, int x, int y,
                                int color, ApexTheme theme) {
        if (text != null) drawText(g, font, text.getString(), x, y, color, theme);
    }

    /** Logs each theme/text pair once when worst-case backing contrast falls below WCAG AA. */
    private static void warnIfLowContrast(String text, int foreground, ApexTheme theme) {
        // This runs from text drawing, which can happen dozens of times per frame.
        // Cache both passing and failing combinations before doing luminance math.
        String key = theme.index() + "|" + Integer.toHexString(theme.surfaceColor())
                + "|" + Integer.toHexString(foreground) + "|" + text;
        if (!CONTRAST_CHECKED.add(key)) return;

        int backingAlpha = theme.textBackingAlpha();
        // Frosted Glass uses a panel-wide 32% milky haze over a nearly opaque blurred snapshot;
        // model that material in the diagnostic without drawing per-label chips.
        int backing = backingAlpha > 0 ? theme.textBackingColor()
                : theme.index() == 12 ? 0xFFF4F8FC : theme.surfaceColor();
        int alpha = backingAlpha > 0 ? backingAlpha
                : theme.index() == 12 ? 235 : theme.surfaceAlpha();
        int overBlack = composite(backing, 0xFF000000, alpha);
        int overWhite = composite(backing, 0xFFFFFFFF, alpha);
        int foregroundAlpha = (foreground >>> 24) & 255;
        int foregroundOverBlack = composite(foreground, overBlack, foregroundAlpha);
        int foregroundOverWhite = composite(foreground, overWhite, foregroundAlpha);
        float contrast = Math.min(contrastRatio(foregroundOverBlack, overBlack),
                contrastRatio(foregroundOverWhite, overWhite));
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
                VisualSettings.secondaryColor, hovered, pressed, selected, false);
    }

    /** All material surfaces are rendered here; the explicit Theme argument also powers picker previews. */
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
        if (x2 - x1 < 3 || y2 - y1 < 3) return;
        int index = theme.styleIndex();
        int w = x2 - x1;
        int h = y2 - y1;
        boolean largeSurface = w > 520 || h > 160;
        int radius = Math.max(0, Math.min(theme.cornerRadius(), Math.min(w / 2, h / 2)));
        int stateColor = selected ? theme.selectedFill()
                : pressed ? theme.pressedFill() : hovered ? theme.hoverFill() : theme.surfaceColor();
        // All materials retain their identity while the chosen accent gently tints every surface.
        float tint = selected ? 0.08f : hovered ? 0.05f : 0.02f;
        int face = blendRgb(stateColor, accent, tint);

        if (allowShadow && !largeSurface && !VisualSettings.lightweightUi
                && index != 5 && index != 3 && theme.elevation() > 0
                && theme.outerShadowAlpha() > 0) {
            drawSoftShadow(g, x1, y1, x2, y2, radius,
                    theme.outerShadowColor(), theme.outerShadowAlpha(), theme.elevation());
        }

        switch (index) {
            case 0 -> { // Satin Acrylic: layered tint, crisp rim, no framebuffer sampling.
                drawRounded(g, x1, y1, x2, y2, radius, withAlpha(face, 224));
                drawRounded(g, x1 + 1, y1 + 1, x2 - 1, y2 - 1,
                        Math.max(0, radius - 1), withAlpha(theme.hazeColor(), 22));
                drawBorder(g, x1, y1, x2, y2, radius, theme, 1,
                        selected ? 210 : 148);
                if (!VisualSettings.lightweightUi) {
                    drawSpecularRim(g, x1, y1, x2, y2, radius, theme);
                    if (w > radius * 2 + 8 && h > 6) {
                        g.fillGradient(x1 + radius + 3, y1 + 2, x2 - radius - 3, y1 + 3,
                                withAlpha(accent, 142), withAlpha(secondary, 35));
                    }
                }
            }
            case 1 -> { // Frosted Glass: restrained matte haze over the optional vanilla menu blur.
                drawRounded(g, x1, y1, x2, y2, radius, withAlpha(face, 112));
                drawRounded(g, x1 + 1, y1 + 1, x2 - 1, y2 - 1,
                        Math.max(0, radius - 1), withAlpha(theme.hazeColor(), 68));
                drawBorder(g, x1, y1, x2, y2, radius, theme, 1,
                        selected ? 118 : 72);
                if (w > radius * 2 + 8 && h > 7) {
                    g.fillGradient(x1 + radius + 2, y1 + 1, x2 - radius - 2, y1 + 2,
                            withAlpha(theme.specularColor(), 38), 0x00FFFFFF);
                }
            }
            case 2 -> { // Translucent Glass: live-scene translucency with a distinct sea-glass finish.
                boolean tealGlass = theme.index() == ApexClassicTheme.LIQUID_GLASS;
                int glassAlpha = tealGlass
                        ? Math.min(theme.surfaceAlpha(), 154)
                        : theme.surfaceAlpha();
                drawRounded(g, x1, y1, x2, y2, radius,
                        withAlpha(face, tealGlass ? 14 : 24));
                drawRounded(g, x1, y1, x2, y2, radius, withAlpha(face, glassAlpha));
                if (w > radius * 2 + 6 && h > 5) {
                    g.fillGradient(x1 + radius + 2, y1 + 2, x2 - radius - 2,
                            y1 + Math.max(3, h / 3),
                            withAlpha(blendRgb(theme.gradientStart(), accent, tealGlass ? 0.08f : 0.18f),
                                    tealGlass ? 42 : 28),
                            withAlpha(blendRgb(theme.gradientEnd(), secondary, 0.18f), 0));
                }
                if (tealGlass && !VisualSettings.lightweightUi && w > radius * 2 + 12) {
                    int sheen = withAlpha(theme.specularColor(), 62);
                    drawRounded(g, x1 + radius + 4, y1 + 2, x2 - radius - 4, y1 + 3,
                            1, sheen);
                    g.fillGradient(x1 + radius + 4, y1 + 4, x2 - radius - 4,
                            y1 + Math.max(6, h / 5),
                            withAlpha(theme.specularColor(), 24), 0x00FFFFFF);
                }
                drawBorder(g, x1, y1, x2, y2, radius, theme, 1,
                        selected ? (tealGlass ? 214 : 186)
                                : hovered ? (tealGlass ? 170 : 145) : (tealGlass ? 132 : 108));
            }
            case 3 -> { // Neumorphism: broad low-opacity paired shadows; selected parts are inset.
                if (allowShadow && !largeSurface && !VisualSettings.lightweightUi) {
                    drawSoftShadow(g, x1, y1, x2, y2, radius,
                            theme.outerShadowColor(), 40, 8);
                    drawSoftShadow(g, x1, y1, x2, y2, radius,
                            theme.specularColor(), 62, 6, -1, -1);
                }
                drawRounded(g, x1, y1, x2, y2, radius, withAlpha(face, 255));
                if (selected || pressed) {
                    drawInsetBevel(g, x1, y1, x2, y2, radius,
                            theme.innerShadowColor(), theme.specularColor());
                    if (selected && w > radius * 2 + 8) {
                        g.fillGradient(x1 + radius + 3, y2 - 2,
                                x2 - radius - 3, y2 - 1,
                                withAlpha(accent, 138), withAlpha(secondary, 170));
                    }
                } else {
                    drawRounded(g, x1 + 3, y1 + 2, x2 - 3, y1 + 3, 2,
                            withAlpha(theme.specularColor(), 64));
                }
            }
            case 4 -> { // Brass & Leather: tactile details stay on compact controls, not the whole canvas.
                if (largeSurface) {
                    drawRounded(g, x1, y1, x2, y2, radius, withAlpha(face, 255));
                    drawBorder(g, x1, y1, x2, y2, radius, theme, 1,
                            selected ? 185 : 88);
                    if (w > radius * 2 + 8) {
                        g.fillGradient(x1 + radius + 3, y1 + 2, x2 - radius - 3, y1 + 3,
                                withAlpha(theme.specularColor(), 62), 0x00FFFFFF);
                    }
                } else {
                    if (allowShadow && !VisualSettings.lightweightUi) {
                        drawRounded(g, x1 + 1, y1 + 2, x2 + 1, y2 + 2, radius,
                                withAlpha(theme.outerShadowColor(), Math.min(110, theme.outerShadowAlpha())));
                    }
                    drawRounded(g, x1, y1, x2, y2, radius, withAlpha(theme.gradientStart(), 255));
                    if (w > radius * 2 + 6) {
                        g.fillGradient(x1 + radius + 1, y1 + 1, x2 - radius - 1, y2 - 1,
                                withAlpha(blendRgb(theme.gradientEnd(), accent, 0.08f), 255),
                                withAlpha(blendRgb(face, secondary, 0.06f), 255));
                    }
                    drawRounded(g, x1 + 1, y1 + 1, x2 - 1, y1 + 2, Math.min(radius, 2),
                            withAlpha(theme.specularColor(), Math.min(90, theme.specularAlpha())));
                    drawRounded(g, x1 + 2, y2 - 3, x2 - 2, y2 - 1, Math.min(radius, 2),
                            withAlpha(theme.innerShadowColor(), Math.min(95, theme.innerShadowAlpha())));
                    drawBorder(g, x1, y1, x2, y2, radius, theme, 1,
                            selected ? 195 : 120);
                    if (w > 54 && h > 16) {
                        int grain = withAlpha(theme.specularColor(), 10);
                        for (int gy = y1 + 5; gy < y2 - 4; gy += 7) {
                            int gx = x1 + radius + 3 + ((gy / 7) % 3) * 3;
                            if (gx < x2 - radius - 4) g.fill(gx, gy, x2 - radius - 3, gy + 1, grain);
                        }
                    }
                }
            }
            case 5 -> { // Classic matte surface: the same visual language as the original APEX UI.
                drawRounded(g, x1, y1, x2, y2, radius, withAlpha(face, 255));
                int edgeAlpha = selected ? 168 : hovered ? 112 : 58;
                drawBorder(g, x1, y1, x2, y2, radius, theme, 1, edgeAlpha);
                if (selected) {
                    drawRounded(g, x1 + Math.min(8, radius), y2 - 3,
                            x2 - Math.min(8, radius), y2 - 2, 1,
                            withAlpha(accent, 220));
                }
            }
            case 6 -> { // Material Design: elevation levels and a circular press/selection ripple.
                drawRounded(g, x1, y1, x2, y2, radius, withAlpha(face, 255));
                if (theme.borderWidth() > 0) {
                    drawBorder(g, x1, y1, x2, y2, radius, theme,
                            theme.borderWidth(), selected ? 220 : 120);
                }
                if ((hovered || pressed || selected) && !largeSurface) {
                    int cx = (x1 + x2) / 2, cy = (y1 + y2) / 2;
                    int ripple = Math.max(3, Math.min(22, Math.min(w, h) / (selected || pressed ? 2 : 4)));
                    drawRing(g, cx, cy, ripple, withAlpha(accent, selected || pressed ? 72 : 32));
                }
                drawRounded(g, x1 + radius + 2, y1 + 1, x2 - radius - 2, y1 + 2, 1,
                        withAlpha(theme.specularColor(), 52));
            }
            case 7 -> { // Claymorphism
                if (allowShadow && !largeSurface) {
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
            case 8 -> { // Aurora UI: moving blurred gradient blobs behind translucent dark glass.
                float phase = VisualSettings.animationsEnabled && !VisualSettings.reducedMotion
                        ? (System.nanoTime() % 8_000_000_000L) / 8_000_000_000.0f : 0.5f;
                int blobAlpha = largeSurface ? Math.min(18, theme.hazeAlpha()) : Math.min(74, theme.hazeAlpha());
                drawAuroraBlob(g, x1 + w * (0.28f + 0.10f * (float) Math.sin(phase * 6.283f)),
                        y1 + h * 0.42f, Math.max(12, w / 3), Math.max(8, h / 2),
                        blendRgb(theme.gradientStart(), accent, 0.38f), blobAlpha);
                drawAuroraBlob(g, x1 + w * (0.73f + 0.08f * (float) Math.cos(phase * 6.283f)),
                        y1 + h * 0.62f, Math.max(10, w / 4), Math.max(7, h / 2),
                        blendRgb(theme.gradientEnd(), secondary, 0.34f), blobAlpha);
                drawRounded(g, x1, y1, x2, y2, radius, withAlpha(face, theme.surfaceAlpha()));
                drawBorder(g, x1, y1, x2, y2, radius, theme, 1,
                        selected ? 185 : 120);
            }
            case 9 -> { // Prism: scanlines stay inside cards instead of washing over the whole window.
                drawRounded(g, x1, y1, x2, y2, radius, withAlpha(face, theme.surfaceAlpha()));
                if (!largeSurface && w > radius * 2 + 6) {
                    int bandY = y1 + Math.max(2, h / 4);
                    g.fillGradient(x1 + radius, bandY, x2 - radius,
                            Math.min(y2 - 1, bandY + Math.max(3, h / 5)),
                            withAlpha(blendRgb(theme.gradientStart(), accent, 0.32f), 86),
                            withAlpha(blendRgb(theme.gradientEnd(), secondary, 0.32f), 64));
                    for (int scan = y1 + 4; scan < y2 - 3; scan += 7) {
                        g.fill(x1 + radius, scan, x2 - radius, scan + 1,
                                withAlpha(scan % 14 == 0 ? accent : secondary, 12));
                    }
                }
                drawBorder(g, x1, y1, x2, y2, radius, theme, 1,
                        selected ? 190 : 112);
                if (!largeSurface) drawSpecularRim(g, x1, y1, x2, y2, radius, theme);
            }
            default -> drawRounded(g, x1, y1, x2, y2, radius, withAlpha(face, 255));
        }
        // Glass materials are translucent, so selection and hover need an explicit accent state.
        if ((index == 0 || index == 1 || index == 2) && (selected || hovered) && radius > 0) {
            drawGlassStateAccent(g, x1, y1, x2, y2, radius, accent, selected);
        }
    }

    /** Accent tint plus a 2px ring that follows the rounded corners; hover is tint only. */
    private static void drawGlassStateAccent(GuiGraphics g, int x1, int y1, int x2, int y2,
                                             int radius, int accent, boolean selected) {
        drawRounded(g, x1, y1, x2, y2, radius, withAlpha(accent, selected ? 62 : 26));
        if (!selected) return;
        int ring = withAlpha(accent, 240);
        int inset = Math.min(Math.max(1, radius / 2), Math.min(x2 - x1, y2 - y1) / 2);
        g.fill(x1 + inset, y1, x2 - inset, y1 + 2, ring);
        g.fill(x1 + inset, y2 - 2, x2 - inset, y2, ring);
        g.fill(x1, y1 + inset, x1 + 2, y2 - inset, ring);
        g.fill(x2 - 2, y1 + inset, x2, y2 - inset, ring);
        // Corner joins keep the ring continuous instead of leaving gaps at the rounded corners.
        int step = Math.max(1, inset / 2);
        g.fill(x1 + step, y1 + step, x1 + inset, y1 + step + 2, ring);
        g.fill(x2 - inset, y1 + step, x2 - step, y1 + step + 2, ring);
        g.fill(x1 + step, y2 - step - 2, x1 + inset, y2 - step, ring);
        g.fill(x2 - inset, y2 - step - 2, x2 - step, y2 - step, ring);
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
        // Short, dim rim light: capped at 10 px so large panels never get a tall white band.
        int rimHeight = Math.min(10, Math.max(2, (y2 - y1) / 5));
        int rimAlpha = Math.round(theme.specularAlpha() * 0.45f);
        g.fillGradient(x1 + radius + 2, y1 + 1, x2 - radius - 2,
                Math.min(y2 - 1, y1 + 1 + rimHeight),
                withAlpha(theme.specularColor(), rimAlpha),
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
        drawSurface(g, x, y, x + w, y + h, theme, accent, secondary, hovered, false, selected, false);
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
        drawSurface(g, x, y, x + w, y + h, theme, accent, secondary, hovered, false, active, false);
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
        int index = theme.styleIndex();
        int track = blendRgb(theme.toggleOff(), VisualSettings.accentColor, amount);
        int knob = Math.max(8, h - 6);
        int knobX = x + 3 + Math.round((w - knob - 6) * amount);
        int knobColor = theme.sliderKnob();

        switch (index) {
            case 3 -> { // Neumorphic inset track with a raised porcelain knob.
                drawSoftShadow(g, x, y, x + w, y + h, h / 2, theme.outerShadowColor(), 42, 6);
                drawRounded(g, x, y, x + w, y + h, h / 2,
                        blendRgb(theme.surfaceColor(), VisualSettings.accentColor, amount * 0.72f));
                drawInsetBevel(g, x, y, x + w, y + h, h / 2,
                        theme.innerShadowColor(), theme.specularColor());
                drawSoftShadow(g, knobX, y + 2, knobX + knob, y + h - 2,
                        knob / 2, theme.outerShadowColor(), 70, 4);
                drawRounded(g, knobX, y + 2, knobX + knob, y + h - 2, knob / 2, knobColor);
            }
            case 4 -> { // Skeuomorphic track and knob inherit the selected palette.
                drawSoftShadow(g, x, y, x + w, y + h, h / 2,
                        theme.outerShadowColor(), Math.min(110, theme.outerShadowAlpha()), 4);
                drawRounded(g, x, y, x + w, y + h, h / 2, theme.toggleOff());
                drawRounded(g, x + 2, y + 2, x + w - 2, y + h - 2, h / 2 - 2,
                        blendRgb(theme.surfaceColor(), VisualSettings.accentColor, amount * 0.72f));
                drawRounded(g, x + 2, y + 2, x + w - 2, y + 3, 1,
                        withAlpha(theme.specularColor(), Math.min(75, theme.specularAlpha())));
                drawRounded(g, knobX, y + 2, knobX + knob, y + h - 2, knob / 2, knobColor);
            }
            case 5 -> { // Flat circles are crisp: no bevel or dark outline.
                drawRounded(g, x, y, x + w, y + h, h / 2, track);
                drawRounded(g, knobX, y + 3, knobX + knob, y + h - 3, knob / 2, 0xFFFFFFFF);
            }
            case 6 -> { // Material elevation and a softly raised circular knob.
                drawSoftShadow(g, x, y, x + w, y + h, h / 2, theme.outerShadowColor(), 78, 5);
                drawRounded(g, x, y, x + w, y + h, h / 2, track);
                drawRounded(g, knobX - 1, y + 1, knobX + knob + 1, y + h - 1,
                        knob / 2, withAlpha(0xFFFFFFFF, 78));
                drawRounded(g, knobX, y + 2, knobX + knob, y + h - 2, knob / 2, knobColor);
            }
            case 7 -> { // Clay puffy pill and inflated knob.
                drawSoftShadow(g, x, y, x + w, y + h, h / 2, theme.outerShadowColor(), 62, 6);
                drawRounded(g, x - 1, y - 1, x + w + 1, y + h + 1, h / 2,
                        withAlpha(theme.specularColor(), 145));
                drawRounded(g, x, y, x + w, y + h, h / 2, track);
                drawRounded(g, knobX, y + 2, knobX + knob, y + h - 2, knob / 2, 0xFFFFFFFF);
            }
            case 8 -> { // Aurora accent-to-secondary glow track.
                drawRounded(g, x, y, x + w, y + h, h / 2, theme.toggleOff());
                g.fillGradient(x + 2, y + 2, x + w - 2, y + h - 2,
                        withAlpha(blendRgb(theme.gradientStart(), VisualSettings.accentColor, 0.45f), Math.round(amount * 255)),
                        withAlpha(blendRgb(theme.gradientEnd(), VisualSettings.secondaryColor, 0.45f), Math.round(amount * 255)));
                drawRounded(g, knobX, y + 2, knobX + knob, y + h - 2, knob / 2, knobColor);
            }
            case 9 -> { // Prism track uses the preset's own dark base and bright rim.
                drawRounded(g, x, y, x + w, y + h, h / 2, theme.toggleOff());
                drawRounded(g, x, y, x + w, y + 1, 1, withAlpha(theme.borderColor(), 185));
                drawRounded(g, x, y + h - 1, x + w, y + h, 1, withAlpha(theme.borderColor(), 185));
                drawRounded(g, x + 1, y + 1, x + w - 1, y + h - 1, h / 2,
                        withAlpha(VisualSettings.accentColor, Math.round(amount * 160)));
                drawRounded(g, knobX, y + 2, knobX + knob, y + h - 2, knob / 2, knobColor);
            }
            default -> { // Liquid, Frosted and Glass use a clean iOS-style glass switch.
                drawSoftShadow(g, x, y, x + w, y + h, h / 2, theme.outerShadowColor(), 54, 4);
                drawRounded(g, x, y, x + w, y + h, h / 2, track);
                drawRounded(g, x + 1, y + 1, x + w - 1, y + 2, h / 3,
                        withAlpha(theme.specularColor(), Math.min(58, theme.specularAlpha() / 3)));
                drawRounded(g, knobX, y + 2, knobX + knob, y + h - 2, knob / 2, knobColor);
            }
        }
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
        // Slider rows are intentionally shadow-free: nearby rows must never bleed into
        // each other's labels or touch targets, even with high-elevation themes.
        drawSurface(g, x, y, x + w, y + h, theme, accent, secondary,
                hovered, false, false, false);
        String formatted = String.format(java.util.Locale.ROOT,
                max - min <= 2.5 ? "%.2f" : "%.0f", value);
        int valueWidth = font.width(formatted);
        int labelX = x + 12;
        int valueX = x + w - valueWidth - 12;
        // drawText paints a small backing behind each string. Reserve space for both
        // backings so long labels cannot visually collide with the numeric readout.
        int labelMax = Math.max(0, valueX - labelX - 14);
        if (labelMax > 0) {
            String shown = font.width(label) > labelMax
                    ? font.plainSubstrByWidth(label, labelMax) : label;
            if (!shown.isEmpty()) {
                drawText(g, font, shown, labelX, y + 5,
                        enabled ? theme.textPrimary() : theme.textDisabled(), theme);
            }
        }
        drawText(g, font, formatted, valueX, y + 5,
                theme.textSecondary(), theme);

        int trackX = x + ApexUiMetrics.SLIDER_TRACK_INSET;
        int trackRight = x + w - ApexUiMetrics.SLIDER_TRACK_INSET;
        int trackY = y + h - ApexUiMetrics.SLIDER_TRACK_BOTTOM;
        int trackW = Math.max(1, trackRight - trackX);
        double amount = Math.max(0.0, Math.min(1.0,
                (value - min) / Math.max(0.000001, max - min)));
        int knobX = trackX + (int) Math.round(trackW * amount);
        int knobLeft = Math.max(trackX, Math.min(trackRight - 7, knobX - 4));
        // Layer 1: soft track. Layer 2: value fill. Layer 3: moving reflection.
        drawRounded(g, trackX, trackY, trackRight, trackY + 3, 2, theme.sliderTrack());
        drawRounded(g, trackX, trackY, Math.max(trackX + 1, knobX), trackY + 3, 2,
                withAlpha(blendRgb(theme.sliderFill(), accent, 0.68f), enabled ? 255 : 100));
        g.enableScissor(trackX, trackY, trackRight, trackY + 3);
        drawSliderShine(g, trackX, trackRight, trackY, accent);
        g.disableScissor();

        // Layer 4: the thumb always sits above the reflection and remains easy to grab.
        drawRounded(g, knobLeft, trackY - ApexUiMetrics.SLIDER_KNOB_HALF + 1,
                knobLeft + ApexUiMetrics.SLIDER_KNOB_SIZE, trackY + ApexUiMetrics.SLIDER_KNOB_HALF + 1, 4,
                withAlpha(theme.outerShadowColor(), 90));
        drawRounded(g, knobLeft, trackY - ApexUiMetrics.SLIDER_KNOB_HALF,
                knobLeft + ApexUiMetrics.SLIDER_KNOB_SIZE, trackY + ApexUiMetrics.SLIDER_KNOB_HALF, 4,
                hovered ? theme.textPrimary() : theme.sliderKnob());
        // Layer 5: small hover feedback is kept separate from the animated shine.
        if (hovered) {
            drawRounded(g, knobLeft - 1, trackY - ApexUiMetrics.SLIDER_KNOB_HALF - 1,
                    knobLeft + ApexUiMetrics.SLIDER_KNOB_SIZE + 1,
                    trackY + ApexUiMetrics.SLIDER_KNOB_HALF + 1, 5,
                    withAlpha(accent, 42));
        }
    }

    /**
     * A monotonic-clock sine reflection keeps every slider moving at the same rate regardless
     * of dragging, frame rate, or the current numeric value. Reduced Motion replaces it with
     * a restrained stationary highlight. The caller clips this to the actual track.
     */
    private static void drawSliderShine(GuiGraphics g, int left, int right, int y, int accent) {
        boolean moving = VisualSettings.animationsEnabled && !VisualSettings.reducedMotion;
        long now = System.nanoTime();
        long elapsedNanos = sliderShineLastNanos == 0L ? 0L
                : Math.max(0L, now - sliderShineLastNanos);
        // Keep real elapsed time at low FPS, but discard the closed-screen pause on reopen.
        double frameDelta = elapsedNanos > 250_000_000L
                ? 0.0 : elapsedNanos / 1_000_000_000.0;
        // Updating the clock on each draw makes multiple sliders share one frame step.
        // When the screen is closed or Reduced Motion is active, elapsed animation time pauses.
        sliderShineLastNanos = now;
        double position = 0.5;
        if (moving) {
            double speed = Math.max(0.15, Math.min(2.5, VisualSettings.animationSpeed));
            sliderShineElapsedSeconds += frameDelta * speed;
            double phase = sliderShineElapsedSeconds * (Math.PI * 2.0 / 2.8);
            position = 0.5 - 0.5 * Math.cos(phase);
        }

        int trackWidth = Math.max(1, right - left);
        int center = left + (int) Math.round((trackWidth - 1) * position);
        int radius = Math.max(4, Math.min(8, trackWidth / 12));
        for (int offset = -radius; offset <= radius; offset++) {
            float distance = Math.abs(offset) / (float) radius;
            float falloff = 1.0f - distance;
            int alpha = moving
                    ? Math.round(18.0f + 126.0f * falloff * falloff)
                    : Math.round(42.0f + 34.0f * falloff);
            int color = blendRgb(accent, 0xFFFFFFFF, 0.18f + 0.62f * falloff);
            g.fill(center + offset, y, center + offset + 1, y + 3,
                    withAlpha(color, alpha));
        }
    }

    public static void drawCard(GuiGraphics g, int x, int y, int w, int h,
                                boolean hovered, boolean selected) {
        drawCard(g, x, y, w, h, ApexTheme.current(), hovered, selected);
    }

    public static void drawCard(GuiGraphics g, int x, int y, int w, int h,
                                ApexTheme theme, boolean hovered, boolean selected) {
        drawSurface(g, x, y, x + w, y + h, theme,
                VisualSettings.accentColor, VisualSettings.secondaryColor,
                hovered, false, selected, false);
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
        int index = theme.styleIndex();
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
        int radius = Math.min(theme.cornerRadius(), index == 7 ? 8 : 5);
        if (theme.styleIndex() == 3) {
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
        if (theme.styleIndex() == 4) {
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
        drawSurface(g, x1, y1, x2, y2, theme,
                accentColor, VisualSettings.secondaryColor, false, false, false);
        drawBorder(g, x1, y1, x2, y2, r, theme, Math.max(1, theme.borderWidth()),
                Math.round(110.0f * amount));
    }

    private static void drawSoftShadow(GuiGraphics g, int x1, int y1, int x2, int y2,
                                        int radius, int color, int alpha, int spread) {
        if (VisualSettings.lightweightUi) return;
        drawSoftShadow(g, x1, y1, x2, y2, radius, color, alpha, spread, 1, 2);
    }

    private static void drawSoftShadow(GuiGraphics g, int x1, int y1, int x2, int y2,
                                       int radius, int color, int alpha, int spread,
                                       int offsetX, int offsetY) {
        if (VisualSettings.lightweightUi || alpha <= 0 || spread <= 0) return;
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
        int layers = VisualSettings.lightweightUi ? 3 : 8;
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
        int adjustedRadius = Math.round(radius * VisualSettings.uiCornerScale);
        int r = Math.max(0, Math.min(adjustedRadius, Math.min((x2 - x1) / 2, (y2 - y1) / 2)));
        int alpha = Math.round((color >>> 24) * VisualSettings.uiSurfaceOpacity);
        color = (alpha << 24) | (color & 0x00FFFFFF);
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
