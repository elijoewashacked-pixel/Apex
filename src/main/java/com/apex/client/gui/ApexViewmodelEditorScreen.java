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
    private int panelX, panelY, panelW, panelH;
    private int contentTop, viewportBottom, viewportHeight, contentHeight;
    private int mainHeaderY, offhandHeaderY;
    private int scroll;
    private int draggingSlider = -1;

    public ApexViewmodelEditorScreen() {
        super(Component.literal("Apex Live Viewmodel Editor"));
    }

    @Override
    protected void init() {
        panelW = Math.min(PANEL_WIDTH, Math.max(260, width - 16));
        panelH = Math.min(MAX_PANEL_HEIGHT, Math.max(180, height - 16));
        panelX = Math.max(8, width - panelW - 8);
        panelY = Math.max(8, (height - panelH) / 2);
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
        graphics.drawString(font, "APEX  /  VIEWMODEL STUDIO", panelX + 15, panelY + 13,
                0xFFF1F7FF, false);
        graphics.drawString(font, "LIVE FIRST-PERSON RENDER  ·  INSTANT APPLY",
                panelX + 15, panelY + 30, 0xFF91A5BC, false);

        int doneX = panelX + panelW - 75;
        drawGlassSurface(graphics, doneX, panelY + 10, doneX + 61, panelY + 31,
                7, 0xB83C6680, 70, 50);
        graphics.drawString(font, "DONE", doneX + 18, panelY + 17, 0xFFFFFFFF, false);

        Minecraft client = Minecraft.getInstance();
        if (client.player == null || !client.options.getCameraType().isFirstPerson()) {
            String message = client.player == null
                    ? "Join a world to edit the live viewmodel."
                    : "Switch to first-person view to see the live hand.";
            graphics.drawString(font, message, panelX + 15, panelY + 45, 0xFFFFD58F, false);
        }
        graphics.fill(panelX + 12, panelY + 39, panelX + panelW - 12, panelY + 40,
                withAlpha(0xFFFFFFFF, 28));

        graphics.enableScissor(panelX + 7, contentTop, panelX + panelW - 7, viewportBottom);
        drawSection(graphics, "MAIN HAND", mainHeaderY);
        drawSection(graphics, "OFF HAND", offhandHeaderY);
        for (SliderControl slider : sliders) {
            drawSlider(graphics, slider, mouseX, mouseY);
        }
        graphics.disableScissor();

        if (maxScroll() > 0) drawScrollbar(graphics);
        graphics.fill(panelX + 12, panelY + panelH - 33, panelX + panelW - 12,
                panelY + panelH - 32, withAlpha(0xFFFFFFFF, 28));
        graphics.drawString(font, "Drag a track to adjust  ·  ESC to exit",
                panelX + 15, panelY + panelH - 22, 0xFF8296AD, false);
    }

    private void drawSection(GuiGraphics g, String label, int offset) {
        int y = contentTop + offset - scroll;
        if (y + SECTION_HEIGHT < contentTop || y > viewportBottom) return;
        g.drawString(font, label, panelX + 14, y + 5, VisualSettings.accentColor, false);
        int buttonX = panelX + panelW - 70;
        drawGlassSurface(g, buttonX, y + 1, buttonX + 55, y + 19,
                6, 0x8A243A50, 44, 25);
        g.drawString(font, "RESET", buttonX + 10, y + 6, 0xFFE0EAF4, false);
    }

    private void drawSlider(GuiGraphics g, SliderControl slider, int mouseX, int mouseY) {
        int rowY = contentTop + slider.contentY() - scroll;
        if (rowY + ROW_HEIGHT < contentTop || rowY > viewportBottom) return;
        boolean hovered = mouseX >= panelX + 9 && mouseX <= panelX + panelW - 9
                && mouseY >= rowY && mouseY <= rowY + ROW_HEIGHT - 2;
        int rowRight = panelX + panelW - 10;
        drawGlassSurface(g, panelX + 9, rowY + 1, rowRight, rowY + ROW_HEIGHT - 2,
                6, hovered ? 0x86324D66 : 0x6C182A3C,
                hovered ? 52 : 30, hovered ? 35 : 18);

        String label = slider.label().toUpperCase(java.util.Locale.ROOT);
        g.drawString(font, label, panelX + 17, rowY + 4, 0xFFDCE8F4, false);
        String value = String.format(java.util.Locale.ROOT, "%.2f", slider.getter().getAsDouble());
        g.drawString(font, value, rowRight - font.width(value) - 9, rowY + 4,
                VisualSettings.accentColor, false);

        int trackX = panelX + 18;
        int trackRight = panelX + panelW - 19;
        int trackY = rowY + 21;
        int trackWidth = Math.max(1, trackRight - trackX);
        double amount = (slider.getter().getAsDouble() - slider.min())
                / Math.max(0.000001, slider.max() - slider.min());
        amount = Math.max(0.0, Math.min(1.0, amount));
        int knobX = trackX + (int) Math.round(trackWidth * amount);
        round(g, trackX, trackY, trackRight, trackY + 3, 2, 0xB63D526A);
        round(g, trackX, trackY, knobX, trackY + 3, 2,
                withAlpha(VisualSettings.accentColor, 235));
        round(g, knobX - 4, trackY - 4, knobX + 5, trackY + 5, 5, 0xD9B6CEE2);
        round(g, knobX - 2, trackY - 2, knobX + 3, trackY + 3, 4, 0xFFF5FAFF);
    }

    private void drawScrollbar(GuiGraphics g) {
        int trackX = panelX + panelW - 5;
        int trackY = contentTop + 2;
        int trackBottom = viewportBottom - 2;
        int trackHeight = Math.max(1, trackBottom - trackY);
        int thumbHeight = Math.max(24, Math.min(trackHeight,
                Math.round(trackHeight * (viewportHeight / (float) contentHeight))));
        int travel = Math.max(0, trackHeight - thumbHeight);
        int thumbY = trackY + Math.round(travel * (scroll / (float) maxScroll()));
        g.fill(trackX, trackY, trackX + 2, trackBottom, 0x553D5065);
        round(g, trackX - 1, thumbY, trackX + 3, thumbY + thumbHeight, 2,
                withAlpha(VisualSettings.accentColor, 210));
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
            VisualSettings.swingIntensity = 0.75f;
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
        if (x2 - x1 < 4 || y2 - y1 < 4) return;
        round(g, x1, y1, x2, y2, radius, withAlpha(0xFFB9D9EF, rimAlpha));
        round(g, x1 + 1, y1 + 1, x2 - 1, y2 - 1, Math.max(0, radius - 1), fill);
        if (x2 - x1 > radius * 2 + 4) {
            g.fill(x1 + radius + 2, y1 + 1, x2 - radius - 2, y1 + 2,
                    withAlpha(0xFFFFFFFF, highlightAlpha));
        }
    }

    private static void round(GuiGraphics g, int x1, int y1, int x2, int y2,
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
            int inset = r - (int) Math.floor(Math.sqrt(r * r - (r - row - 0.5) * (r - row - 0.5)));
            g.fill(x1 + inset, y1 + row, x2 - inset, y1 + row + 1, color);
            g.fill(x1 + inset, y2 - row - 1, x2 - inset, y2 - row, color);
        }
    }

    private static int withAlpha(int color, int alpha) {
        return (Math.max(0, Math.min(255, alpha)) << 24) | (color & 0x00FFFFFF);
    }

    @Override
    public void onClose() {
        VisualSettings.viewmodelEditorActive = false;
        ClientConfig.save();
        super.onClose();
    }

    @Override
    public void removed() {
        VisualSettings.viewmodelEditorActive = false;
        super.removed();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
