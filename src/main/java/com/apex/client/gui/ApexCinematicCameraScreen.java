package com.apex.client.gui;

import com.apex.client.ApexCinematicCamera;
import com.apex.client.VisualSettings;
import com.apex.client.config.ClientConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

/** Controls for recording and replaying a camera-only cinematic angle path. */
public final class ApexCinematicCameraScreen extends Screen {
    private final Screen parent;
    private int panelX, panelY, panelW, panelH;
    private int dragging = -1;

    public ApexCinematicCameraScreen(Screen parent) {
        super(Component.literal("Apex Cinematic Camera Studio"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        panelW = Math.min(540, width - 24);
        panelH = Math.min(430, height - 24);
        panelX = (width - panelW) / 2;
        panelY = (height - panelH) / 2;
    }

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        graphics.fill(0, 0, width, height, 0x78030A16);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
        ApexTheme theme = ApexTheme.current();
        ApexEditorComponents.drawGlassSurface(g, panelX, panelY,
                panelX + panelW, panelY + panelH, 16,
                0xE10A1422, 90, 54, VisualSettings.accentColor);
        ApexEditorComponents.drawText(g, font, "APEX  /  CINEMATIC CAMERA STUDIO",
                panelX + 18, panelY + 16, theme.textPrimary(), theme);
        ApexEditorComponents.drawText(g, font, "VIEW ANGLES ONLY  ·  PLAYER POSITION AND MOVEMENT ARE UNCHANGED",
                panelX + 18, panelY + 36, theme.textSecondary(), theme);

        String status = ApexCinematicCamera.statusText() + "  ·  "
                + ApexCinematicCamera.frameCount() + " FRAMES  ·  "
                + ApexCinematicCamera.durationLabel();
        ApexEditorComponents.drawText(g, font, status, panelX + 18, panelY + 69,
                theme.textPrimary(), theme);

        int actionWidth = actionButtonWidth();
        drawButton(g, mouseX, mouseY, actionButtonX(0), 92, actionWidth, 30,
                ApexCinematicCamera.isRecording() ? "STOP RECORD" : "RECORD PATH", true);
        drawButton(g, mouseX, mouseY, actionButtonX(1), 92, actionWidth, 30,
                ApexCinematicCamera.isPlaybackActive() ? "STOP PLAY" : "PLAY PATH",
                ApexCinematicCamera.isPlaybackActive() || ApexCinematicCamera.frameCount() >= 2);
        drawButton(g, mouseX, mouseY, actionButtonX(2), 92, actionWidth, 30, "CLEAR PATH",
                ApexCinematicCamera.frameCount() > 0);

        drawToggle(g, mouseX, mouseY, panelY + 151, "CAMERA SMOOTHING",
                VisualSettings.cinematicSmoothingEnabled, 0);
        ApexEditorComponents.drawText(g, font, "SMOOTHING AMOUNT",
                panelX + 18, panelY + 194, theme.textPrimary(), theme);
        ApexEditorComponents.drawSlider(g, font, "Blend", panelX + 18, panelY + 207,
                panelW - 36, 34, VisualSettings.cinematicSmoothing, 0.05, 1.0,
                VisualSettings.accentColor, true, inside(mouseX, mouseY, panelX + 18, panelY + 207, panelW - 36, 34));

        drawToggle(g, mouseX, mouseY, panelY + 259, "CINEMATIC FIELD OF VIEW", 
                VisualSettings.cinematicFovEnabled, 1);
        ApexEditorComponents.drawText(g, font, "TARGET FOV  ·  " + Math.round(VisualSettings.cinematicFov),
                panelX + 18, panelY + 302, theme.textPrimary(), theme);
        ApexEditorComponents.drawSlider(g, font, "FOV", panelX + 18, panelY + 315,
                panelW - 36, 34, VisualSettings.cinematicFov, 70, 110,
                VisualSettings.accentColor, VisualSettings.cinematicFovEnabled,
                inside(mouseX, mouseY, panelX + 18, panelY + 315, panelW - 36, 34));

        drawButton(g, mouseX, mouseY, panelW - 84, panelH - 38, 66, 22, "DONE", true);
        String footerHint = "Angle paths can be saved with your Apex profile.";
        int footerMaxWidth = Math.max(1, panelW - 120);
        if (font.width(footerHint) > footerMaxWidth) {
            footerHint = font.plainSubstrByWidth(footerHint, footerMaxWidth);
        }
        ApexEditorComponents.drawText(g, font, footerHint,
                panelX + 18, panelY + panelH - 28, theme.textSecondary(), theme);
        super.render(g, mouseX, mouseY, delta);
    }

    private int actionButtonWidth() {
        return Math.max(1, Math.min(112, (panelW - 52) / 3));
    }

    private int actionButtonX(int index) {
        return 18 + index * (actionButtonWidth() + 8);
    }

    private void drawToggle(GuiGraphics g, int mx, int my, int y, String label,
                            boolean enabled, int id) {
        int x = panelX + 18, w = panelW - 36;
        boolean hovered = inside(mx, my, x, y - 5, w, 28);
        ApexEditorComponents.drawRow(g, x, y - 5, w, 28, ApexTheme.current(), hovered, false);
        ApexEditorComponents.drawText(g, font, label, x + 10, y + 4,
                ApexTheme.current().textPrimary(), ApexTheme.current());
        ApexEditorComponents.drawToggle(g, x + w - 51, y - 1, 40, 20,
                ApexTheme.current(), enabled ? 1.0f : 0.0f);
    }

    private void drawButton(GuiGraphics g, int mx, int my, int xOff, int yOff,
                            int w, int h, String label, boolean enabled) {
        int x = panelX + xOff, y = panelY + yOff;
        ApexEditorComponents.drawButton(g, font, x, y, w, h, label, enabled,
                inside(mx, my, x, y, w, h), false);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (event.button() != GLFW.GLFW_MOUSE_BUTTON_LEFT) return super.mouseClicked(event, doubleClick);
        double mx = event.x(), my = event.y();
        if (inside(mx, my, panelX + panelW - 84, panelY + panelH - 38, 66, 22)) {
            onClose(); return true;
        }
        if (inside(mx, my, panelX + actionButtonX(0), panelY + 92, actionButtonWidth(), 30)) {
            if (ApexCinematicCamera.isRecording()) ApexCinematicCamera.stopRecording();
            else ApexCinematicCamera.startRecording();
            ClientConfig.save(); return true;
        }
        if (inside(mx, my, panelX + actionButtonX(1), panelY + 92, actionButtonWidth(), 30)) {
            ApexCinematicCamera.togglePlayback(); return true;
        }
        if (inside(mx, my, panelX + actionButtonX(2), panelY + 92, actionButtonWidth(), 30)) {
            ApexCinematicCamera.clearPath(); ClientConfig.save(); return true;
        }
        int x = panelX + 18, w = panelW - 36;
        if (inside(mx, my, x, panelY + 146, w, 30)) {
            VisualSettings.cinematicSmoothingEnabled = !VisualSettings.cinematicSmoothingEnabled;
            ClientConfig.save(); return true;
        }
        if (inside(mx, my, x, panelY + 254, w, 30)) {
            VisualSettings.cinematicFovEnabled = !VisualSettings.cinematicFovEnabled;
            ClientConfig.save(); return true;
        }
        if (inside(mx, my, x, panelY + 207, w, 34)) {
            dragging = 0; updateSmoothing(mx); return true;
        }
        if (inside(mx, my, x, panelY + 315, w, 34)) {
            dragging = 1; updateFov(mx); return true;
        }
        return inside(mx, my, panelX, panelY, panelW, panelH)
                || super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        if (dragging >= 0 && event.button() == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            if (dragging == 0) updateSmoothing(event.x());
            else updateFov(event.x());
            return true;
        }
        return super.mouseDragged(event, dx, dy);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        if (dragging >= 0 && event.button() == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            dragging = -1; ClientConfig.save(); return true;
        }
        return super.mouseReleased(event);
    }

    private void updateSmoothing(double mx) {
        int x = panelX + 26, w = Math.max(1, panelW - 52);
        VisualSettings.cinematicSmoothing = (float) (0.05 + Math.max(0.0,
                Math.min(1.0, (mx - x) / w)) * 0.95);
    }

    private void updateFov(double mx) {
        int x = panelX + 26, w = Math.max(1, panelW - 52);
        VisualSettings.cinematicFov = (float) (70.0 + Math.max(0.0,
                Math.min(1.0, (mx - x) / w)) * 40.0);
    }

    private static boolean inside(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx <= x + w && my >= y && my <= y + h;
    }

    @Override
    public void onClose() {
        ApexCinematicCamera.stopRecording();
        ApexCinematicCamera.stopPlayback();
        ClientConfig.save();
        Minecraft.getInstance().setScreen(parent);
    }

    @Override
    public boolean isPauseScreen() { return false; }
}