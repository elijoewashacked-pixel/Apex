package com.apex.client.gui;

import com.apex.client.VisualSettings;
import com.apex.client.config.ClientConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

/** Dedicated live preview and settings for the client-side entity hurt tint. */
public final class ApexHitColorEditorScreen extends Screen {
    private enum Slider { RED, GREEN, BLUE, COVERAGE, OPACITY, INTENSITY, FADE_IN, DURATION, FADE_OUT }
    private record Rect(int x, int y, int w, int h) {}

    private final Screen parent;
    private int panelX, panelY, panelW, panelH, controlX, controlW, rowGap;
    private Slider dragging;
    private Rect resetRect, doneRect, enabledRect, smoothRect, blendRect;

    public ApexHitColorEditorScreen(Screen parent) {
        super(Component.literal("Apex Hit Color"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        panelW = Math.min(760, width - 24);
        panelH = Math.min(570, height - 20);
        panelX = (width - panelW) / 2;
        panelY = (height - panelH) / 2;
        controlX = panelX + 24;
        controlW = Math.min(390, panelW - 300);
        rowGap = Math.max(30, Math.min(38, (panelH - 190) / Slider.values().length));
        enabledRect = new Rect(controlX, panelY + 55, controlW, 24);
        smoothRect = new Rect(controlX, panelY + 84, controlW / 2 - 5, 23);
        blendRect = new Rect(controlX + controlW / 2 + 5, panelY + 84, controlW / 2 - 5, 23);
        resetRect = new Rect(panelX + 24, panelY + panelH - 42, 142, 26);
        doneRect = new Rect(panelX + panelW - 106, panelY + panelH - 42, 82, 26);
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float delta) {
        // Retain the live world behind this visual settings panel.
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
        ApexTheme theme = ApexTheme.current();
        ApexEditorComponents.drawGlassSurface(g, panelX, panelY, panelX + panelW,
                panelY + panelH, 16, 0xE00A1422, 72, 46, VisualSettings.accentColor);
        ApexEditorComponents.drawTextScaled(g, font, "HIT COLOR", panelX + 24, panelY + 16,
                1.18f, theme.textPrimary(), theme);
        ApexEditorComponents.drawText(g, font,
                "CLIENT-SIDE ENTITY TINT  ·  DOES NOT CHANGE DAMAGE OR HITBOXES",
                panelX + 24, panelY + 39, theme.textSecondary(), theme);

        drawToggle(g, enabledRect, "ENABLE HIT COLOR", VisualSettings.hitColorEnabled);
        drawToggle(g, smoothRect, "SMOOTH TRANSITIONS", VisualSettings.hitColorSmoothTransitions);
        String mode = switch (VisualSettings.hitColorBlendMode) {
            case 1 -> "ADDITIVE";
            case 2 -> "MULTIPLY";
            default -> "TINT";
        };
        ApexEditorComponents.drawPill(g, font, blendRect.x(), blendRect.y(),
                blendRect.w(), blendRect.h(), "BLEND  " + mode, false, VisualSettings.accentColor);

        Slider[] sliders = Slider.values();
        for (int i = 0; i < sliders.length; i++) {
            Slider slider = sliders[i];
            Rect r = sliderRect(i);
            ApexEditorComponents.drawSlider(g, font, label(slider), r.x(), r.y(), r.w(), r.h(),
                    value(slider), minimum(slider), maximum(slider),
                    theme, VisualSettings.accentColor, VisualSettings.secondaryColor,
                    true, contains(mouseX, mouseY, r));
        }

        drawPreview(g, theme, mouseX, mouseY);
        ApexEditorComponents.drawPill(g, font, resetRect.x(), resetRect.y(),
                resetRect.w(), resetRect.h(), "RESET TO DEFAULT", false, VisualSettings.accentColor);
        ApexEditorComponents.drawPill(g, font, doneRect.x(), doneRect.y(),
                doneRect.w(), doneRect.h(), "DONE", false, VisualSettings.accentColor);
        ApexEditorComponents.drawText(g, font, "Changes save automatically.",
                panelX + 182, panelY + panelH - 33, theme.textMuted(), theme);
    }

    private void drawPreview(GuiGraphics g, ApexTheme theme, int mouseX, int mouseY) {
        int x = panelX + controlW + 64;
        int y = panelY + 105;
        int w = panelX + panelW - 24 - x;
        int h = panelH - 168;
        ApexEditorComponents.drawCard(g, x, y, w, h, theme,
                contains(mouseX, mouseY, new Rect(x, y, w, h)), false);
        ApexEditorComponents.drawText(g, font, "LIVE COLOR PREVIEW",
                x + 12, y + 12, theme.textPrimary(), theme);
        int color = previewColor();
        int swatchY = y + 36;
        g.fill(x + 12, swatchY, x + w - 12, swatchY + 18, color);
        ApexEditorComponents.drawText(g, font, String.format("#%06X", VisualSettings.hitColor & 0xFFFFFF),
                x + 12, swatchY + 25, theme.textSecondary(), theme);

        float blend = (VisualSettings.hitColorCoverage / 100.0f)
                * (VisualSettings.hitColorOpacity / 100.0f)
                * (VisualSettings.hitColorIntensity / 100.0f);
        int base = 0xFF8795A7;
        int rendered = blend(base, VisualSettings.hitColor, blend);
        int cx = x + w / 2;
        int headX = cx - 19;
        int modelY = y + 92;
        int modelAlpha = VisualSettings.hitColorEnabled ? rendered : base;
        ApexEditorComponents.drawRounded(g, headX, modelY, headX + 38, modelY + 38, 12, modelAlpha);
        ApexEditorComponents.drawRounded(g, cx - 29, modelY + 43, cx + 29, modelY + 112, 12, modelAlpha);
        ApexEditorComponents.drawRounded(g, cx - 51, modelY + 48, cx - 34, modelY + 108, 7, modelAlpha);
        ApexEditorComponents.drawRounded(g, cx + 34, modelY + 48, cx + 51, modelY + 108, 7, modelAlpha);
        ApexEditorComponents.drawRounded(g, cx - 26, modelY + 112, cx - 5, modelY + 172, 6, modelAlpha);
        ApexEditorComponents.drawRounded(g, cx + 5, modelY + 112, cx + 26, modelY + 172, 6, modelAlpha);

        ApexEditorComponents.drawText(g, font, "Coverage  " + Math.round(VisualSettings.hitColorCoverage) + "%",
                x + 12, y + h - 68, theme.textSecondary(), theme);
        ApexEditorComponents.drawText(g, font, "Opacity  " + Math.round(VisualSettings.hitColorOpacity) + "%",
                x + 12, y + h - 52, theme.textSecondary(), theme);
        ApexEditorComponents.drawText(g, font, "Intensity  " + Math.round(VisualSettings.hitColorIntensity) + "%",
                x + 12, y + h - 36, theme.textSecondary(), theme);
    }

    private int previewColor() {
        float mix = VisualSettings.hitColorOpacity / 100.0f
                * VisualSettings.hitColorIntensity / 100.0f;
        return blend(0xFF8795A7, VisualSettings.hitColor,
                (VisualSettings.hitColorCoverage / 100.0f) * mix);
    }

    private static int blend(int a, int b, float t) {
        float amount = Math.max(0.0f, Math.min(1.0f, t));
        int r = Math.round(((a >>> 16) & 255) * (1 - amount) + ((b >>> 16) & 255) * amount);
        int green = Math.round(((a >>> 8) & 255) * (1 - amount) + ((b >>> 8) & 255) * amount);
        int blue = Math.round((a & 255) * (1 - amount) + (b & 255) * amount);
        return 0xFF000000 | (r << 16) | (green << 8) | blue;
    }

    private void drawToggle(GuiGraphics g, Rect r, String label, boolean enabled) {
        ApexEditorComponents.drawRow(g, r.x(), r.y(), r.w(), r.h(),
                ApexTheme.current(), false, false);
        ApexEditorComponents.drawText(g, font, label, r.x() + 10, r.y() + 7,
                ApexTheme.current().textPrimary(), ApexTheme.current());
        ApexEditorComponents.drawSwitch(g, r.x() + r.w() - 46, r.y() + 3,
                38, 18, enabled ? 1.0f : 0.0f);
    }

    private Rect sliderRect(int index) {
        return new Rect(controlX, panelY + 116 + index * rowGap, controlW, rowGap - 3);
    }

    private String label(Slider s) {
        return switch (s) {
            case RED -> "COLOR RED";
            case GREEN -> "COLOR GREEN";
            case BLUE -> "COLOR BLUE";
            case COVERAGE -> "HIT COLOR COVERAGE (%)";
            case OPACITY -> "HIT COLOR OPACITY (%)";
            case INTENSITY -> "HIT COLOR INTENSITY (%)";
            case FADE_IN -> "FADE-IN (MS)";
            case DURATION -> "EFFECT DURATION (MS)";
            case FADE_OUT -> "FADE-OUT (MS)";
        };
    }

    private double value(Slider s) {
        return switch (s) {
            case RED -> (VisualSettings.hitColor >>> 16) & 255;
            case GREEN -> (VisualSettings.hitColor >>> 8) & 255;
            case BLUE -> VisualSettings.hitColor & 255;
            case COVERAGE -> VisualSettings.hitColorCoverage;
            case OPACITY -> VisualSettings.hitColorOpacity;
            case INTENSITY -> VisualSettings.hitColorIntensity;
            case FADE_IN -> VisualSettings.hitColorFadeInMs;
            case DURATION -> VisualSettings.hitColorDurationMs;
            case FADE_OUT -> VisualSettings.hitColorFadeOutMs;
        };
    }

    private double minimum(Slider s) { return 0.0; }
    private double maximum(Slider s) {
        return switch (s) {
            case RED, GREEN, BLUE -> 255.0;
            case COVERAGE, OPACITY, INTENSITY -> 100.0;
            case FADE_IN -> 1000.0;
            case DURATION -> 3000.0;
            case FADE_OUT -> 2000.0;
        };
    }

    private void update(Slider s, double mouseX) {
        Rect r = sliderRect(s.ordinal());
        double amount = Math.max(0.0, Math.min(1.0,
                (mouseX - r.x() - 9.0) / Math.max(1.0, r.w() - 18.0)));
        int channel = (int) Math.round(amount * 255.0);
        switch (s) {
            case RED -> VisualSettings.hitColor = 0xFF000000 | (channel << 16)
                    | (VisualSettings.hitColor & 0x0000FFFF);
            case GREEN -> VisualSettings.hitColor = 0xFF000000 | (VisualSettings.hitColor & 0x00FF00FF)
                    | (channel << 8);
            case BLUE -> VisualSettings.hitColor = 0xFF000000 | (VisualSettings.hitColor & 0x00FFFF00)
                    | channel;
            case COVERAGE -> VisualSettings.hitColorCoverage = (float) (amount * 100.0);
            case OPACITY -> VisualSettings.hitColorOpacity = (float) (amount * 100.0);
            case INTENSITY -> VisualSettings.hitColorIntensity = (float) (amount * 100.0);
            case FADE_IN -> VisualSettings.hitColorFadeInMs = (int) Math.round(amount * 1000.0);
            case DURATION -> VisualSettings.hitColorDurationMs = (int) Math.round(amount * 3000.0);
            case FADE_OUT -> VisualSettings.hitColorFadeOutMs = (int) Math.round(amount * 2000.0);
        }
        VisualSettings.sanitize();
        ClientConfig.save();
    }

    private static boolean contains(double x, double y, Rect r) {
        return x >= r.x() && x <= r.x() + r.w() && y >= r.y() && y <= r.y() + r.h();
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (event.button() != GLFW.GLFW_MOUSE_BUTTON_LEFT) return super.mouseClicked(event, doubleClick);
        double mx = event.x(), my = event.y();
        if (contains(mx, my, doneRect)) {
            onClose();
            return true;
        }
        if (contains(mx, my, resetRect)) {
            VisualSettings.resetHitColor();
            ClientConfig.save();
            return true;
        }
        if (contains(mx, my, enabledRect)) {
            VisualSettings.hitColorEnabled = !VisualSettings.hitColorEnabled;
            ClientConfig.save();
            return true;
        }
        if (contains(mx, my, smoothRect)) {
            VisualSettings.hitColorSmoothTransitions = !VisualSettings.hitColorSmoothTransitions;
            ClientConfig.save();
            return true;
        }
        if (contains(mx, my, blendRect)) {
            VisualSettings.hitColorBlendMode = (VisualSettings.hitColorBlendMode + 1) % 3;
            ClientConfig.save();
            return true;
        }
        for (Slider s : Slider.values()) {
            Rect r = sliderRect(s.ordinal());
            if (contains(mx, my, r)) {
                dragging = s;
                update(s, mx);
                return true;
            }
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double deltaX, double deltaY) {
        if (dragging != null && event.button() == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            update(dragging, event.x());
            return true;
        }
        return super.mouseDragged(event, deltaX, deltaY);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        if (dragging != null && event.button() == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            dragging = null;
            ClientConfig.save();
            return true;
        }
        return super.mouseReleased(event);
    }

    @Override
    public void onClose() {
        ClientConfig.save();
        Minecraft.getInstance().setScreen(parent);
    }

    @Override
    public boolean isPauseScreen() { return false; }
}
