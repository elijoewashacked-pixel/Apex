package com.apex.client.gui;

import com.apex.client.VisualSettings;
import com.apex.client.config.ClientConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

/** Dedicated editor for the first-person front/back swing transform. */
public final class ApexSwingAnimationScreen extends Screen {
    private enum Slider { SPEED, DURATION, INTENSITY, DEPTH, PITCH, SMOOTHNESS, TRANSITION }
    private record Rect(int x, int y, int w, int h) {}

    private final Screen parent;
    private int panelX, panelY, panelW, panelH, sliderX, sliderW;
    private Slider dragging;
    private Rect resetRect, doneRect;

    public ApexSwingAnimationScreen(Screen parent) {
        super(Component.literal("Apex Hit Swing Animation"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        panelW = Math.min(650, width - 24);
        panelH = Math.min(500, height - 20);
        panelX = (width - panelW) / 2;
        panelY = (height - panelH) / 2;
        sliderX = panelX + 24;
        sliderW = panelW - 48;
        resetRect = new Rect(panelX + 24, panelY + panelH - 44, 154, 27);
        doneRect = new Rect(panelX + panelW - 108, panelY + panelH - 44, 84, 27);
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float delta) {
        // Keep the game scene visible behind the preview and controls.
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
        ApexTheme theme = ApexTheme.current();
        ApexEditorComponents.drawGlassSurface(g, panelX, panelY, panelX + panelW,
                panelY + panelH, 16, 0xE00A1422, 72, 46, VisualSettings.accentColor);
        ApexEditorComponents.drawTextScaled(g, font, "HIT SWING ANIMATION",
                panelX + 24, panelY + 17, 1.18f, theme.textPrimary(), theme);
        ApexEditorComponents.drawText(g, font,
                "FRONT / BACK VIEWMODEL MOTION  ·  ORIGINAL VALUES RESTORE THE CURRENT DEFAULT",
                panelX + 24, panelY + 40, theme.textSecondary(), theme);

        for (Slider s : Slider.values()) {
            Rect r = sliderRect(s);
            ApexEditorComponents.drawSlider(g, font, label(s), r.x(), r.y(), r.w(), r.h(),
                    value(s), minimum(s), maximum(s), theme, VisualSettings.accentColor,
                    VisualSettings.secondaryColor, true, contains(mouseX, mouseY, r));
        }

        int previewX = panelX + panelW - 154;
        int previewY = panelY + 76;
        ApexEditorComponents.drawCard(g, previewX, previewY, 126, 178, theme, false, false);
        ApexEditorComponents.drawText(g, font, "DEFAULT", previewX + 12, previewY + 12,
                theme.textSecondary(), theme);
        ApexEditorComponents.drawRounded(g, previewX + 44, previewY + 44,
                previewX + 82, previewY + 82, 11, 0xFF8C9CAF);
        ApexEditorComponents.drawRounded(g, previewX + 34, previewY + 88,
                previewX + 92, previewY + 145, 12, 0xFF63768D);
        ApexEditorComponents.drawText(g, font, "Preview in-game",
                previewX + 8, previewY + 153, theme.textMuted(), theme);

        ApexEditorComponents.drawPill(g, font, resetRect.x(), resetRect.y(),
                resetRect.w(), resetRect.h(), "RESET TO DEFAULT", false, VisualSettings.accentColor);
        ApexEditorComponents.drawPill(g, font, doneRect.x(), doneRect.y(),
                doneRect.w(), doneRect.h(), "DONE", false, VisualSettings.accentColor);
    }

    private Rect sliderRect(Slider s) {
        int top = panelY + 76;
        int right = panelX + panelW - 172;
        int width = Math.max(120, right - sliderX - 14);
        return new Rect(sliderX, top + s.ordinal() * 43, width, 39);
    }

    private String label(Slider s) {
        return switch (s) {
            case SPEED -> "SWING SPEED";
            case DURATION -> "SWING DURATION";
            case INTENSITY -> "SWING INTENSITY";
            case DEPTH -> "FORWARD / BACK MOVEMENT";
            case PITCH -> "PITCH MOVEMENT";
            case SMOOTHNESS -> "ANIMATION SMOOTHNESS";
            case TRANSITION -> "TRANSITION SPEED";
        };
    }

    private double value(Slider s) {
        return switch (s) {
            case SPEED -> VisualSettings.swingSpeed;
            case DURATION -> VisualSettings.swingDuration;
            case INTENSITY -> VisualSettings.swingIntensity;
            case DEPTH -> VisualSettings.swingDepth;
            case PITCH -> VisualSettings.swingPitch;
            case SMOOTHNESS -> VisualSettings.swingSmoothness;
            case TRANSITION -> VisualSettings.swingTransitionSpeed;
        };
    }

    private double minimum(Slider s) {
        return switch (s) {
            case SPEED, DURATION, TRANSITION -> 0.25;
            case INTENSITY -> 0.0;
            case DEPTH -> 0.0;
            case PITCH -> 0.0;
            case SMOOTHNESS -> 0.0;
        };
    }

    private double maximum(Slider s) {
        return switch (s) {
            case SPEED, TRANSITION -> 2.5;
            case DURATION -> 2.0;
            case INTENSITY -> 1.5;
            case DEPTH -> 0.35;
            case PITCH -> 25.0;
            case SMOOTHNESS -> 1.0;
        };
    }

    private void update(Slider s, double mouseX) {
        Rect r = sliderRect(s);
        double t = Math.max(0.0, Math.min(1.0, (mouseX - r.x() - 9.0) / Math.max(1.0, r.w() - 18.0)));
        double next = minimum(s) + (maximum(s) - minimum(s)) * t;
        switch (s) {
            case SPEED -> VisualSettings.swingSpeed = (float) next;
            case DURATION -> VisualSettings.swingDuration = (float) next;
            case INTENSITY -> VisualSettings.swingIntensity = (float) next;
            case DEPTH -> VisualSettings.swingDepth = (float) next;
            case PITCH -> VisualSettings.swingPitch = (float) next;
            case SMOOTHNESS -> VisualSettings.swingSmoothness = (float) next;
            case TRANSITION -> VisualSettings.swingTransitionSpeed = (float) next;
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
        double x = event.x(), y = event.y();
        if (contains(x, y, doneRect)) {
            onClose();
            return true;
        }
        if (contains(x, y, resetRect)) {
            VisualSettings.resetHitSwingAnimation();
            ClientConfig.save();
            return true;
        }
        for (Slider s : Slider.values()) {
            if (contains(x, y, sliderRect(s))) {
                dragging = s;
                update(s, x);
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
