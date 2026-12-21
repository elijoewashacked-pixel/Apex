package com.apex.client.gui;

import com.apex.client.ApexZoom;
import com.apex.client.VisualSettings;
import com.apex.client.config.ClientConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

/** Settings panel for the hold-to-zoom feature. */
public final class ApexZoomSettingsScreen extends Screen {
    private final Screen parent;
    private int panelX, panelY, panelW, panelH;
    private boolean draggingStrength;
    private boolean draggingSensitivity;
    private boolean waitingForKey;

    public ApexZoomSettingsScreen(Screen parent) {
        super(Component.literal("Apex Zoom Studio"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        panelW = Math.min(520, width - 24);
        panelH = Math.min(370, height - 24);
        panelX = (width - panelW) / 2;
        panelY = (height - panelH) / 2;
    }

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        graphics.fill(0, 0, width, height, 0x85030914);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
        ApexTheme theme = ApexTheme.current();
        ApexEditorComponents.drawGlassSurface(g, panelX, panelY,
                panelX + panelW, panelY + panelH, 16,
                0xE20A1322, 92, 56, VisualSettings.accentColor);
        ApexEditorComponents.drawText(g, font, "APEX  /  ZOOM STUDIO",
                panelX + 20, panelY + 18, theme.textPrimary(), theme);
        ApexEditorComponents.drawText(g, font, "HOLD TO ZOOM  ·  RELEASE TO RETURN",
                panelX + 20, panelY + 39, theme.textSecondary(), theme);

        drawToggle(g, mouseX, mouseY, "ZOOM SYSTEM", VisualSettings.zoomEnabled, panelY + 78);
        drawToggle(g, mouseX, mouseY, "SMOOTH IN / OUT", VisualSettings.zoomSmooth, panelY + 118);

        int sliderX = panelX + 18;
        int sliderY = panelY + 166;
        int sliderW = panelW - 36;
        ApexEditorComponents.drawText(g, font, "ZOOM STRENGTH",
                sliderX + 2, sliderY - 17, theme.textSecondary(), theme);
        ApexEditorComponents.drawSlider(g, font, "Magnification", sliderX, sliderY,
                sliderW, 42, VisualSettings.zoomStrength, 2.0, 12.0,
                VisualSettings.accentColor, VisualSettings.zoomEnabled,
                inside(mouseX, mouseY, sliderX, sliderY, sliderW, 42));

        int sensitivityY = panelY + 220;
        ApexEditorComponents.drawText(g, font, "LOOK SENSITIVITY AT FULL ZOOM",
                sliderX + 2, sensitivityY - 17, theme.textSecondary(), theme);
        ApexEditorComponents.drawSlider(g, font, "Mouse sensitivity",
                sliderX, sensitivityY, sliderW, 42,
                VisualSettings.zoomSensitivity, 0.10, 1.0,
                VisualSettings.accentColor, VisualSettings.zoomEnabled,
                inside(mouseX, mouseY, sliderX, sensitivityY, sliderW, 42));

        String keyLine = waitingForKey
                ? "PRESS ANY KEY  ·  ESC TO CANCEL"
                : "HOLD  " + ApexZoom.keyLabel() + "  TO ZOOM";
        ApexEditorComponents.drawText(g, font, keyLine,
                panelX + 20, panelY + 278,
                waitingForKey ? VisualSettings.accentColor : theme.textPrimary(), theme);
        ApexEditorComponents.drawText(g, font, "Normal sensitivity returns smoothly when zoom is released.",
                panelX + 20, panelY + 298, theme.textSecondary(), theme);

        int buttonY = panelY + panelH - 39;
        ApexEditorComponents.drawButton(g, font, panelX + panelW - 204, buttonY,
                92, 24, waitingForKey ? "PRESS KEY" : "CHANGE KEY",
                true, inside(mouseX, mouseY, panelX + panelW - 204, buttonY, 92, 24), false);
        ApexEditorComponents.drawButton(g, font, panelX + panelW - 104, buttonY,
                84, 24, "DONE", true,
                inside(mouseX, mouseY, panelX + panelW - 104, buttonY, 84, 24), true);
        super.render(g, mouseX, mouseY, delta);
    }

    private void drawToggle(GuiGraphics g, int mx, int my, String label,
                            boolean enabled, int y) {
        int x = panelX + 18;
        int w = panelW - 36;
        boolean hovered = inside(mx, my, x, y - 5, w, 28);
        ApexEditorComponents.drawRow(g, x, y - 5, w, 28, ApexTheme.current(), hovered, false);
        ApexEditorComponents.drawText(g, font, label, x + 10, y + 4,
                ApexTheme.current().textPrimary(), ApexTheme.current());
        ApexEditorComponents.drawToggle(g, x + w - 51, y - 1, 40, 20,
                ApexTheme.current(), enabled ? 1.0f : 0.0f);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (event.button() != GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            return super.mouseClicked(event, doubleClick);
        }
        double mx = event.x();
        double my = event.y();
        int x = panelX + 18;
        int w = panelW - 36;

        if (inside(mx, my, x, panelY + 73, w, 30)) {
            VisualSettings.zoomEnabled = !VisualSettings.zoomEnabled;
            ClientConfig.save();
            return true;
        }
        if (inside(mx, my, x, panelY + 113, w, 30)) {
            VisualSettings.zoomSmooth = !VisualSettings.zoomSmooth;
            ClientConfig.save();
            return true;
        }

        int sliderX = panelX + 18;
        int sliderY = panelY + 166;
        int sliderW = panelW - 36;
        if (inside(mx, my, sliderX, sliderY, sliderW, 42)) {
            draggingStrength = true;
            updateStrength(mx);
            return true;
        }

        int sensitivityY = panelY + 220;
        if (inside(mx, my, sliderX, sensitivityY, sliderW, 42)) {
            draggingSensitivity = true;
            updateSensitivity(mx);
            return true;
        }

        int buttonY = panelY + panelH - 39;
        if (inside(mx, my, panelX + panelW - 204, buttonY, 92, 24)) {
            waitingForKey = !waitingForKey;
            return true;
        }
        if (inside(mx, my, panelX + panelW - 104, buttonY, 84, 24)) {
            onClose();
            return true;
        }
        return inside(mx, my, panelX, panelY, panelW, panelH)
                || super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (waitingForKey) {
            if (event.key() == GLFW.GLFW_KEY_ESCAPE) {
                waitingForKey = false;
                return true;
            }
            if (event.key() == GLFW.GLFW_KEY_UNKNOWN || event.key() < 0) return true;
            ApexZoom.setKeyCode(event.key());
            Minecraft.getInstance().options.save();
            waitingForKey = false;
            ClientConfig.save();
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        if (event.button() == GLFW.GLFW_MOUSE_BUTTON_LEFT && draggingStrength) {
            updateStrength(event.x());
            return true;
        }
        if (event.button() == GLFW.GLFW_MOUSE_BUTTON_LEFT && draggingSensitivity) {
            updateSensitivity(event.x());
            return true;
        }
        return super.mouseDragged(event, dx, dy);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        if (event.button() == GLFW.GLFW_MOUSE_BUTTON_LEFT
                && (draggingStrength || draggingSensitivity)) {
            draggingStrength = false;
            draggingSensitivity = false;
            ClientConfig.save();
            return true;
        }
        return super.mouseReleased(event);
    }

    private void updateStrength(double mouseX) {
        int sliderX = panelX + 18;
        int sliderW = panelW - 36;
        int trackX = sliderX + ApexUiMetrics.SLIDER_TRACK_INSET;
        int trackW = Math.max(1, sliderW - ApexUiMetrics.SLIDER_TRACK_INSET * 2);
        double amount = Math.max(0.0, Math.min(1.0, (mouseX - trackX) / trackW));
        VisualSettings.zoomStrength = Math.max(2.0f, Math.min(12.0f,
                Math.round((float) (2.0 + amount * 10.0))));
    }

    private void updateSensitivity(double mouseX) {
        int sliderX = panelX + 18;
        int sliderW = panelW - 36;
        int trackX = sliderX + ApexUiMetrics.SLIDER_TRACK_INSET;
        int trackW = Math.max(1, sliderW - ApexUiMetrics.SLIDER_TRACK_INSET * 2);
        double amount = Math.max(0.0, Math.min(1.0, (mouseX - trackX) / trackW));
        VisualSettings.zoomSensitivity = Math.max(0.10f, Math.min(1.0f,
                Math.round((float) (0.10 + amount * 0.90) * 100.0f) / 100.0f));
    }

    private static boolean inside(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx <= x + w && my >= y && my <= y + h;
    }

    @Override
    public void onClose() {
        ClientConfig.save();
        Minecraft.getInstance().setScreen(parent);
    }
}
