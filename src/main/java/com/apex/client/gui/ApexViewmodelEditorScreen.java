package com.apex.client.gui;

import com.apex.client.VisualSettings;
import com.apex.client.config.ClientConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;
import java.util.function.DoubleConsumer;
import java.util.function.DoubleSupplier;

/**
 * Transparent in-world editor. Minecraft renders the real first-person hand and held item
 * before this screen, so every adjustment is visible against the live game view.
 */
public final class ApexViewmodelEditorScreen extends Screen {
    private static final int PANEL_WIDTH = 356;
    private static final int MAX_PANEL_HEIGHT = 620;
    private static final int ROW_HEIGHT = 29;
    private static final int SECTION_HEIGHT = 22;

    private record SliderControl(String label, DoubleSupplier getter, DoubleConsumer setter,
                                 double min, double max, int contentY) {}

    private final List<SliderControl> sliders = new ArrayList<>();
    private final boolean previousHideGui;
    private boolean guiStateRestored;
    private int panelX, panelY, panelW, panelH;
    private int contentTop, viewportBottom, viewportHeight, contentHeight;
    private int mainHeaderY, offhandHeaderY;
    private int scroll;
    private int draggingSlider = -1;

    public ApexViewmodelEditorScreen() {
        super(Component.literal("Apex Live Viewmodel Editor"));
        this.previousHideGui = Minecraft.getInstance().options.hideGui;
    }

    @Override
    protected void init() {
        VisualSettings.viewmodelEditorActive = true;
        // GameRenderer only draws first-person hands/items when hideGui is false.
        // GuiMixin independently cancels the vanilla HUD pass while this editor is active.
        Minecraft client = Minecraft.getInstance();
        client.options.hideGui = false;
        panelW = Math.max(1, Math.min(PANEL_WIDTH, width - 16));
        panelH = Math.max(1, Math.min(MAX_PANEL_HEIGHT, height - 16));
        panelX = Math.max(0, width - panelW - 8);
        panelY = Math.max(0, (height - panelH) / 2);
        contentTop = panelY + 64;
        viewportBottom = panelY + panelH - 43;
        viewportHeight = Math.max(1, viewportBottom - contentTop);

        sliders.clear();
        int offset = 0;
        mainHeaderY = offset;
        offset += SECTION_HEIGHT;
        offset = addMainHandSliders(offset);
        offhandHeaderY = offset;
        offset += SECTION_HEIGHT;
        offset = addOffHandSliders(offset);
        contentHeight = offset;
        scroll = Math.max(0, Math.min(scroll, maxScroll()));
    }

    private int addMainHandSliders(int offset) {
        add("Main hand X position", () -> VisualSettings.viewmodelX,
                v -> VisualSettings.viewmodelX = (float) v, -0.5, 0.5, offset); offset += ROW_HEIGHT;
        add("Main hand Y position", () -> VisualSettings.viewmodelY,
                v -> VisualSettings.viewmodelY = (float) v, -0.5, 0.5, offset); offset += ROW_HEIGHT;
        add("Main hand Z position", () -> VisualSettings.viewmodelZ,
                v -> VisualSettings.viewmodelZ = (float) v, -0.5, 0.5, offset); offset += ROW_HEIGHT;
        add("Main hand X rotation", () -> VisualSettings.viewmodelRotationX,
                v -> VisualSettings.viewmodelRotationX = (float) v, -45, 45, offset); offset += ROW_HEIGHT;
        add("Main hand Y rotation", () -> VisualSettings.viewmodelRotationY,
                v -> VisualSettings.viewmodelRotationY = (float) v, -45, 45, offset); offset += ROW_HEIGHT;
        add("Main hand Z rotation", () -> VisualSettings.viewmodelRotationZ,
                v -> VisualSettings.viewmodelRotationZ = (float) v, -45, 45, offset); offset += ROW_HEIGHT;
        add("Main hand scale", () -> VisualSettings.viewmodelScale,
                v -> VisualSettings.viewmodelScale = (float) v, 0.5, 1.6, offset); offset += ROW_HEIGHT;
        add("Swing intensity", () -> VisualSettings.swingIntensity,
                v -> VisualSettings.swingIntensity = (float) v, 0.0, 1.5, offset); offset += ROW_HEIGHT;
        add("Swing speed", () -> VisualSettings.swingSpeed,
                v -> VisualSettings.swingSpeed = (float) v, 0.25, 2.5, offset); offset += ROW_HEIGHT;
        add("Swing duration", () -> VisualSettings.swingDuration,
                v -> VisualSettings.swingDuration = (float) v, 0.25, 2.0, offset); offset += ROW_HEIGHT;
        add("Swing depth", () -> VisualSettings.swingDepth,
                v -> VisualSettings.swingDepth = (float) v, 0.0, 0.35, offset); offset += ROW_HEIGHT;
        add("Swing pitch", () -> VisualSettings.swingPitch,
                v -> VisualSettings.swingPitch = (float) v, 0.0, 25.0, offset); offset += ROW_HEIGHT;
        add("Swing smoothness", () -> VisualSettings.swingSmoothness,
                v -> VisualSettings.swingSmoothness = (float) v, 0.0, 1.0, offset); offset += ROW_HEIGHT;
        add("Swing transition speed", () -> VisualSettings.swingTransitionSpeed,
                v -> VisualSettings.swingTransitionSpeed = (float) v, 0.25, 2.5, offset); offset += ROW_HEIGHT;
        return offset;
    }

    private int addOffHandSliders(int offset) {
        add("Off hand X position", () -> VisualSettings.offhandViewmodelX,
                v -> VisualSettings.offhandViewmodelX = (float) v, -0.5, 0.5, offset); offset += ROW_HEIGHT;
        add("Off hand Y position", () -> VisualSettings.offhandViewmodelY,
                v -> VisualSettings.offhandViewmodelY = (float) v, -0.5, 0.5, offset); offset += ROW_HEIGHT;
        add("Off hand Z position", () -> VisualSettings.offhandViewmodelZ,
                v -> VisualSettings.offhandViewmodelZ = (float) v, -0.5, 0.5, offset); offset += ROW_HEIGHT;
        add("Off hand X rotation", () -> VisualSettings.offhandViewmodelRotationX,
                v -> VisualSettings.offhandViewmodelRotationX = (float) v, -45, 45, offset); offset += ROW_HEIGHT;
        add("Off hand Y rotation", () -> VisualSettings.offhandViewmodelRotationY,
                v -> VisualSettings.offhandViewmodelRotationY = (float) v, -45, 45, offset); offset += ROW_HEIGHT;
        add("Off hand Z rotation", () -> VisualSettings.offhandViewmodelRotationZ,
                v -> VisualSettings.offhandViewmodelRotationZ = (float) v, -45, 45, offset); offset += ROW_HEIGHT;
        add("Off hand scale", () -> VisualSettings.offhandViewmodelScale,
                v -> VisualSettings.offhandViewmodelScale = (float) v, 0.5, 1.6, offset); offset += ROW_HEIGHT;
        return offset;
    }

    private void add(String label, DoubleSupplier getter, DoubleConsumer setter,
                     double min, double max, int contentY) {
        sliders.add(new SliderControl(label, getter, setter, min, max, contentY));
    }

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        // No full-screen dimming or blur: preserve the live, sharply rendered hand and world.
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        drawGlassSurface(graphics, panelX, panelY, panelX + panelW, panelY + panelH,
                15, 0xD50A1422, 66, 42);
        ApexEditorComponents.drawText(graphics, font, "APEX  /  VIEWMODEL STUDIO", panelX + 15, panelY + 13,
                ApexTheme.current().textPrimary(), ApexTheme.current());
        ApexEditorComponents.drawText(graphics, font, "LIVE PREVIEW  ·  HUD HIDDEN",
                panelX + 15, panelY + 30, ApexTheme.current().textSecondary(), ApexTheme.current());

        int doneX = panelX + panelW - 75;
        ApexEditorComponents.drawButton(graphics, font, doneX, panelY + 10,
                61, 21, "DONE", true, false, true);

        Minecraft client = Minecraft.getInstance();
        if (client.player == null || !client.options.getCameraType().isFirstPerson()) {
            String message = client.player == null
                    ? "Join a world to edit the live viewmodel."
                    : "Switch to first-person view to see the live hand.";
            ApexEditorComponents.drawText(graphics, font, message, panelX + 15, panelY + 45, ApexTheme.current().textWarning(), ApexTheme.current());
        }
        graphics.fill(panelX + 12, panelY + 39, panelX + panelW - 12, panelY + 40,
                withAlpha(ApexTheme.current().specularColor(), Math.max(14, ApexTheme.current().specularAlpha() / 4)));

        graphics.enableScissor(panelX + 7, contentTop, panelX + panelW - 7, viewportBottom);
        drawSection(graphics, "MAIN HAND", mainHeaderY);
        drawSection(graphics, "OFF HAND", offhandHeaderY);
        for (SliderControl slider : sliders) {
            drawSlider(graphics, slider, mouseX, mouseY);
        }
        graphics.disableScissor();

        if (maxScroll() > 0) drawScrollbar(graphics);
        graphics.fill(panelX + 12, panelY + panelH - 33, panelX + panelW - 12,
                panelY + panelH - 32, withAlpha(ApexTheme.current().specularColor(), Math.max(14, ApexTheme.current().specularAlpha() / 4)));
        String footerHint = "Drag sliders to adjust  ·  ESC TO EXIT";
        if (font.width(footerHint) > panelW - 30) {
            footerHint = font.plainSubstrByWidth(footerHint, Math.max(1, panelW - 30));
        }
        ApexEditorComponents.drawText(graphics, font, footerHint,
                panelX + 15, panelY + panelH - 22, ApexTheme.current().textSecondary(), ApexTheme.current());
    }

    private void drawSection(GuiGraphics g, String label, int offset) {
        int y = contentTop + offset - scroll;
        if (y + SECTION_HEIGHT < contentTop || y > viewportBottom) return;
        ApexEditorComponents.drawText(g, font, label, panelX + 14, y + 5,
                ApexTheme.current().textPrimary(), ApexTheme.current());
        int buttonX = panelX + panelW - 70;
        ApexEditorComponents.drawButton(g, font, buttonX, y + 1,
                55, 18, "RESET", true, false, false);
    }

    private void drawSlider(GuiGraphics g, SliderControl slider, int mouseX, int mouseY) {
        int rowY = contentTop + slider.contentY() - scroll;
        if (rowY + ROW_HEIGHT < contentTop || rowY > viewportBottom) return;
        boolean hovered = mouseX >= panelX + 9 && mouseX <= panelX + panelW - 9
                && mouseY >= rowY && mouseY <= rowY + ROW_HEIGHT - 2;
        ApexEditorComponents.drawSlider(g, font, slider.label(),
                panelX + 9, rowY + 1, panelW - 19, ROW_HEIGHT - 3,
                slider.getter().getAsDouble(), slider.min(), slider.max(),
                VisualSettings.accentColor, true, hovered);
    }

    private void drawScrollbar(GuiGraphics g) {
        ApexEditorComponents.drawScrollbar(g, panelX + panelW - 5,
                contentTop + 2, viewportBottom - 2,
                viewportHeight, contentHeight, scroll, VisualSettings.accentColor);
    }

    private int maxScroll() {
        return Math.max(0, contentHeight - viewportHeight);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (event.button() != GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            return super.mouseClicked(event, doubleClick);
        }
        double mouseX = event.x();
        double mouseY = event.y();

        int doneX = panelX + panelW - 75;
        if (inside(mouseX, mouseY, doneX, panelY + 10, 61, 21)) {
            onClose();
            return true;
        }

        int mainResetY = contentTop + mainHeaderY - scroll;
        int offResetY = contentTop + offhandHeaderY - scroll;
        int resetX = panelX + panelW - 70;
        if (inside(mouseX, mouseY, resetX, mainResetY + 1, 55, 18)
                && mainResetY >= contentTop && mainResetY + 20 <= viewportBottom) {
            resetHand(true);
            return true;
        }
        if (inside(mouseX, mouseY, resetX, offResetY + 1, 55, 18)
                && offResetY >= contentTop && offResetY + 20 <= viewportBottom) {
            resetHand(false);
            return true;
        }

        for (int i = 0; i < sliders.size(); i++) {
            SliderControl slider = sliders.get(i);
            int rowY = contentTop + slider.contentY() - scroll;
            if (inside(mouseX, mouseY, panelX + 9, rowY + 1, panelW - 19, ROW_HEIGHT - 3)
                    && rowY >= contentTop && rowY + ROW_HEIGHT <= viewportBottom) {
                draggingSlider = i;
                updateSlider(slider, mouseX);
                return true;
            }
        }
        return inside(mouseX, mouseY, panelX, panelY, panelW, panelH)
                || super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double offsetX, double offsetY) {
        if (draggingSlider >= 0 && event.button() == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            updateSlider(sliders.get(draggingSlider), event.x());
            return true;
        }
        return super.mouseDragged(event, offsetX, offsetY);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        if (event.button() == GLFW.GLFW_MOUSE_BUTTON_LEFT && draggingSlider >= 0) {
            draggingSlider = -1;
            ClientConfig.save();
            return true;
        }
        return super.mouseReleased(event);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY,
                                 double horizontalAmount, double verticalAmount) {
        if (inside(mouseX, mouseY, panelX + 7, contentTop, panelW - 14, viewportHeight)) {
            scroll = Math.max(0, Math.min(maxScroll(),
                    scroll - (int) Math.round(verticalAmount * 24.0)));
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
    }

    private void updateSlider(SliderControl slider, double mouseX) {
        int trackX = panelX + 18;
        int trackWidth = Math.max(1, panelW - 37);
        double amount = Math.max(0.0, Math.min(1.0, (mouseX - trackX) / trackWidth));
        slider.setter().accept(slider.min() + (slider.max() - slider.min()) * amount);
        VisualSettings.sanitize();
    }

    private void resetHand(boolean mainHand) {
        if (mainHand) {
            VisualSettings.viewmodelX = 0.0f;
            VisualSettings.viewmodelY = 0.0f;
            VisualSettings.viewmodelZ = 0.0f;
            VisualSettings.viewmodelRotationX = 0.0f;
            VisualSettings.viewmodelRotationY = 0.0f;
            VisualSettings.viewmodelRotationZ = 0.0f;
            VisualSettings.viewmodelScale = 1.0f;
            VisualSettings.resetHitSwingAnimation();
        } else {
            VisualSettings.offhandViewmodelX = 0.0f;
            VisualSettings.offhandViewmodelY = 0.0f;
            VisualSettings.offhandViewmodelZ = 0.0f;
            VisualSettings.offhandViewmodelRotationX = 0.0f;
            VisualSettings.offhandViewmodelRotationY = 0.0f;
            VisualSettings.offhandViewmodelRotationZ = 0.0f;
            VisualSettings.offhandViewmodelScale = 1.0f;
        }
        VisualSettings.sanitize();
        ClientConfig.save();
    }

    private static boolean inside(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx <= x + w && my >= y && my <= y + h;
    }

    private static void drawGlassSurface(GuiGraphics g, int x1, int y1, int x2, int y2,
                                          int radius, int fill, int rimAlpha, int highlightAlpha) {
        ApexEditorComponents.drawGlassSurface(g, x1, y1, x2, y2, radius,
                fill, rimAlpha, highlightAlpha, VisualSettings.accentColor);
    }

    private static void round(GuiGraphics g, int x1, int y1, int x2, int y2,
                              int radius, int color) {
        ApexEditorComponents.drawRounded(g, x1, y1, x2, y2, radius, color);
    }

    private static int withAlpha(int color, int alpha) {
        return ApexEditorComponents.withAlpha(color, alpha);
    }

    @Override
    public void onClose() {
        VisualSettings.viewmodelEditorActive = false;
        restoreGuiState();
        ClientConfig.save();
        super.onClose();
    }

    @Override
    public void removed() {
        VisualSettings.viewmodelEditorActive = false;
        restoreGuiState();
        super.removed();
    }

    private void restoreGuiState() {
        if (guiStateRestored) return;
        Minecraft client = Minecraft.getInstance();
        client.options.hideGui = previousHideGui;
        client.options.save();
        guiStateRestored = true;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
