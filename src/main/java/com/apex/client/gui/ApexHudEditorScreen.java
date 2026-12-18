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
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.DoubleConsumer;
import java.util.function.DoubleSupplier;
import java.util.function.IntConsumer;
import java.util.function.IntSupplier;

/** Live editor for individually positioned APEX telemetry elements. */
public final class ApexHudEditorScreen extends Screen {
    private static final int PANEL_WIDTH = 420;
    private static final int MAX_PANEL_HEIGHT = 700;
    private static final int ENTRY_HEIGHT = 104;
    private static final int CARD_HEIGHT = 98;

    private enum Axis { X, Y, SCALE }

    private record HudElement(String label, BooleanSupplier enabled, Consumer<Boolean> setEnabled,
                              IntSupplier x, IntConsumer setX, IntSupplier y, IntConsumer setY,
                              DoubleSupplier scale, DoubleConsumer setScale, int defaultY) {}

    private record SliderRegion(Axis axis, int x, int y, int width, int height) {}

    private final Screen parent;
    private final List<HudElement> elements = new ArrayList<>();
    private int panelX, panelY, panelW, panelH;
    private int contentTop, viewportBottom, viewportHeight, contentHeight;
    private int scroll;
    private HudElement draggingElement;
    private SliderRegion draggingRegion;

    public ApexHudEditorScreen(Screen parent) {
        super(Component.literal("Apex HUD Studio"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        panelW = Math.min(PANEL_WIDTH, Math.max(250, width - 16));
        panelH = Math.min(MAX_PANEL_HEIGHT, Math.max(220, height - 16));
        panelX = Math.max(8, width - panelW - 8);
        panelY = Math.max(8, (height - panelH) / 2);
        contentTop = panelY + 76;
        viewportBottom = panelY + panelH - 42;
        viewportHeight = Math.max(1, viewportBottom - contentTop);

        elements.clear();
        elements.add(new HudElement("FPS",
                () -> VisualSettings.hudShowFps, value -> VisualSettings.hudShowFps = value,
                () -> VisualSettings.hudFpsX, value -> VisualSettings.hudFpsX = value,
                () -> VisualSettings.hudFpsY, value -> VisualSettings.hudFpsY = value,
                () -> VisualSettings.hudFpsScale, value -> VisualSettings.hudFpsScale = (float) value,
                14));
        elements.add(new HudElement("COORDINATES",
                () -> VisualSettings.hudShowCoordinates, value -> VisualSettings.hudShowCoordinates = value,
                () -> VisualSettings.hudCoordinatesX, value -> VisualSettings.hudCoordinatesX = value,
                () -> VisualSettings.hudCoordinatesY, value -> VisualSettings.hudCoordinatesY = value,
                () -> VisualSettings.hudCoordinatesScale, value -> VisualSettings.hudCoordinatesScale = (float) value,
                30));
        elements.add(new HudElement("PING",
                () -> VisualSettings.hudShowPing, value -> VisualSettings.hudShowPing = value,
                () -> VisualSettings.hudPingX, value -> VisualSettings.hudPingX = value,
                () -> VisualSettings.hudPingY, value -> VisualSettings.hudPingY = value,
                () -> VisualSettings.hudPingScale, value -> VisualSettings.hudPingScale = (float) value,
                46));
        elements.add(new HudElement("WORLD TIME",
                () -> VisualSettings.hudShowWorldTime, value -> VisualSettings.hudShowWorldTime = value,
                () -> VisualSettings.hudWorldTimeX, value -> VisualSettings.hudWorldTimeX = value,
                () -> VisualSettings.hudWorldTimeY, value -> VisualSettings.hudWorldTimeY = value,
                () -> VisualSettings.hudWorldTimeScale, value -> VisualSettings.hudWorldTimeScale = (float) value,
                62));
        elements.add(new HudElement("BIOME",
                () -> VisualSettings.hudShowBiome, value -> VisualSettings.hudShowBiome = value,
                () -> VisualSettings.hudBiomeX, value -> VisualSettings.hudBiomeX = value,
                () -> VisualSettings.hudBiomeY, value -> VisualSettings.hudBiomeY = value,
                () -> VisualSettings.hudBiomeScale, value -> VisualSettings.hudBiomeScale = (float) value,
                78));
        contentHeight = elements.size() * ENTRY_HEIGHT;
        scroll = Math.max(0, Math.min(scroll, maxScroll()));
    }

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        // Leave the world and live HUD visible behind this transparent editor panel.
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        drawGlassSurface(graphics, panelX, panelY, panelX + panelW, panelY + panelH,
                15, 0xD50A1422, 66, 42);
        graphics.drawString(font, "APEX  /  HUD STUDIO", panelX + 15, panelY + 12,
                0xFFF1F7FF, false);
        graphics.drawString(font, "LIVE HUD OVERLAY  ·  EACH ELEMENT MOVES INDEPENDENTLY",
                panelX + 15, panelY + 29, 0xFF91A5BC, false);

        int doneX = panelX + panelW - 75;
        drawPill(graphics, doneX, panelY + 10, 61, 21, "DONE", false);
        graphics.drawString(font, "MASTER HUD", panelX + 15, panelY + 51,
                0xFFB7C8DA, false);
        int masterX = panelX + 92;
        drawPill(graphics, masterX, panelY + 46, 56, 20,
                VisualSettings.hudEnabled ? "ON" : "OFF", VisualSettings.hudEnabled);
        graphics.drawString(font, "Toggle, move, resize, or reset each item below.",
                masterX + 65, panelY + 51, 0xFF8296AD, false);
        graphics.fill(panelX + 12, panelY + 70, panelX + panelW - 12, panelY + 71,
                withAlpha(0xFFFFFFFF, 28));

        Minecraft client = Minecraft.getInstance();
        if (client.player == null) {
            graphics.drawString(font, "Join a world to see the live HUD behind this editor.",
                    panelX + 15, contentTop - 13, 0xFFFFD58F, false);
        } else if (client.options.hideGui) {
            graphics.drawString(font, "Turn off Hide GUI to see the live HUD preview.",
                    panelX + 15, contentTop - 13, 0xFFFFD58F, false);
        }

        graphics.enableScissor(panelX + 7, contentTop, panelX + panelW - 7, viewportBottom);
        for (int i = 0; i < elements.size(); i++) {
            drawElementCard(graphics, elements.get(i), i, mouseX, mouseY);
        }
        graphics.disableScissor();

        if (maxScroll() > 0) drawScrollbar(graphics);
        graphics.fill(panelX + 12, panelY + panelH - 33, panelX + panelW - 12,
                panelY + panelH - 32, withAlpha(0xFFFFFFFF, 28));
        graphics.drawString(font, "ESC / DONE to return  ·  changes save automatically",
                panelX + 15, panelY + panelH - 22, 0xFF8296AD, false);
    }

    private void drawElementCard(GuiGraphics g, HudElement element, int index,
                                 int mouseX, int mouseY) {
        int cardX = panelX + 10;
        int cardY = contentTop + index * ENTRY_HEIGHT - scroll;
        int cardW = panelW - 20;
        if (cardY + CARD_HEIGHT < contentTop || cardY > viewportBottom) return;

        boolean enabled = element.enabled().getAsBoolean();
        drawGlassSurface(g, cardX, cardY, cardX + cardW, cardY + CARD_HEIGHT, 8,
                enabled ? 0x84263C50 : 0x6F152333, enabled ? 56 : 30, 28);
        g.drawString(font, element.label(), cardX + 10, cardY + 8,
                enabled ? 0xFFF0F6FC : 0xFF8294A8, false);

        int statusX = cardX + cardW - 104;
        int resetX = cardX + cardW - 51;
        drawPill(g, statusX, cardY + 4, 48, 20, enabled ? "ON" : "OFF", enabled);
        drawPill(g, resetX, cardY + 4, 42, 20, "RESET", false);

        SliderRegion[] regions = sliderRegions(index);
        drawSlider(g, element, regions[0], "X", mouseX, mouseY);
        drawSlider(g, element, regions[1], "Y", mouseX, mouseY);
        drawSlider(g, element, regions[2], "SCALE", mouseX, mouseY);
    }

    private SliderRegion[] sliderRegions(int index) {
        int cardX = panelX + 10;
        int cardW = panelW - 20;
        int cardY = contentTop + index * ENTRY_HEIGHT - scroll;
        int halfWidth = Math.max(48, (cardW - 34) / 2);
        int firstX = cardX + 10;
        int secondX = firstX + halfWidth + 14;
        return new SliderRegion[] {
                new SliderRegion(Axis.X, firstX, cardY + 29, halfWidth, 27),
                new SliderRegion(Axis.Y, secondX, cardY + 29, halfWidth, 27),
                new SliderRegion(Axis.SCALE, firstX, cardY + 63, cardW - 20, 27)
        };
    }

    private void drawSlider(GuiGraphics g, HudElement element, SliderRegion region,
                            String label, int mouseX, int mouseY) {
        double value = valueOf(element, region.axis());
        double min = minOf(region.axis());
        double max = maxOf(region.axis());
        boolean hovered = inside(mouseX, mouseY, region.x(), region.y(), region.width(), region.height());
        int textColor = element.enabled().getAsBoolean() ? 0xFFDCE8F4 : 0xFF71839A;
        String formatted = region.axis() == Axis.SCALE
                ? String.format(java.util.Locale.ROOT, "%.2fx", value)
                : Integer.toString((int) Math.round(value));
        g.drawString(font, label, region.x() + 2, region.y() + 1, textColor, false);
        g.drawString(font, formatted, region.x() + region.width() - font.width(formatted) - 2,
                region.y() + 1, VisualSettings.accentColor, false);

        int trackX = region.x() + 2;
        int trackRight = region.x() + region.width() - 2;
        int trackY = region.y() + 19;
        int trackWidth = Math.max(1, trackRight - trackX);
        double amount = Math.max(0.0, Math.min(1.0, (value - min) / Math.max(0.000001, max - min)));
        int knobX = trackX + (int) Math.round(trackWidth * amount);
        round(g, trackX, trackY, trackRight, trackY + 3, 2, 0xB63D526A);
        round(g, trackX, trackY, knobX, trackY + 3, 2,
                withAlpha(VisualSettings.accentColor, element.enabled().getAsBoolean() ? 235 : 90));
        round(g, knobX - 4, trackY - 4, knobX + 5, trackY + 5, 5,
                hovered ? 0xFFF7FBFF : 0xD9B6CEE2);
    }

    private void drawPill(GuiGraphics g, int x, int y, int w, int h,
                          String label, boolean active) {
        drawGlassSurface(g, x, y, x + w, y + h, 6,
                active ? 0x9B2A6375 : 0x79314459,
                active ? 65 : 34, active ? 45 : 18);
        g.drawString(font, label, x + (w - font.width(label)) / 2,
                y + (h - font.lineHeight) / 2 + 1,
                active ? 0xFFF1FAFF : 0xFF9AACC0, false);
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

    private double valueOf(HudElement element, Axis axis) {
        return switch (axis) {
            case X -> element.x().getAsInt();
            case Y -> element.y().getAsInt();
            case SCALE -> element.scale().getAsDouble();
        };
    }

    private double minOf(Axis axis) {
        return axis == Axis.SCALE ? 0.5 : 0.0;
    }

    private double maxOf(Axis axis) {
        Minecraft client = Minecraft.getInstance();
        return switch (axis) {
            case X -> Math.max(1, client.getWindow().getGuiScaledWidth());
            case Y -> Math.max(1, client.getWindow().getGuiScaledHeight());
            case SCALE -> 2.5;
        };
    }

    private void updateSlider(HudElement element, SliderRegion region, double mouseX) {
        double min = minOf(region.axis());
        double max = maxOf(region.axis());
        int trackX = region.x() + 2;
        int trackWidth = Math.max(1, region.width() - 4);
        double amount = Math.max(0.0, Math.min(1.0, (mouseX - trackX) / trackWidth));
        double value = min + (max - min) * amount;
        switch (region.axis()) {
            case X -> element.setX().accept((int) Math.round(value));
            case Y -> element.setY().accept((int) Math.round(value));
            case SCALE -> element.setScale().accept(value);
        }
        VisualSettings.sanitize();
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

        int masterX = panelX + 92;
        if (inside(mouseX, mouseY, masterX, panelY + 46, 56, 20)) {
            VisualSettings.hudEnabled = !VisualSettings.hudEnabled;
            ClientConfig.save();
            return true;
        }

        for (int i = 0; i < elements.size(); i++) {
            HudElement element = elements.get(i);
            int cardX = panelX + 10;
            int cardY = contentTop + i * ENTRY_HEIGHT - scroll;
            int cardW = panelW - 20;
            if (cardY < contentTop || cardY + CARD_HEIGHT > viewportBottom) continue;

            int statusX = cardX + cardW - 104;
            int resetX = cardX + cardW - 51;
            if (inside(mouseX, mouseY, statusX, cardY + 4, 48, 20)) {
                element.setEnabled().accept(!element.enabled().getAsBoolean());
                ClientConfig.save();
                return true;
            }
            if (inside(mouseX, mouseY, resetX, cardY + 4, 42, 20)) {
                resetElement(element);
                ClientConfig.save();
                return true;
            }

            for (SliderRegion region : sliderRegions(i)) {
                if (inside(mouseX, mouseY, region.x(), region.y(), region.width(), region.height())) {
                    draggingElement = element;
                    draggingRegion = region;
                    updateSlider(element, region, mouseX);
                    return true;
                }
            }
            if (inside(mouseX, mouseY, cardX, cardY, cardW, CARD_HEIGHT)) return true;
        }

        return inside(mouseX, mouseY, panelX, panelY, panelW, panelH)
                || super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double offsetX, double offsetY) {
        if (draggingElement != null && draggingRegion != null
                && event.button() == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            updateSlider(draggingElement, draggingRegion, event.x());
            return true;
        }
        return super.mouseDragged(event, offsetX, offsetY);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        if (event.button() == GLFW.GLFW_MOUSE_BUTTON_LEFT && draggingElement != null) {
            draggingElement = null;
            draggingRegion = null;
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

    private void resetElement(HudElement element) {
        element.setX().accept(14);
        element.setY().accept(element.defaultY());
        element.setScale().accept(1.0);
        VisualSettings.sanitize();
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
        if (y2 - y1 > 10) {
            g.fill(x1 + 1, y1 + radius + 2, x1 + 2, y2 - radius - 2,
                    withAlpha(VisualSettings.accentColor, Math.max(8, rimAlpha / 3)));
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
        ClientConfig.save();
        Minecraft.getInstance().setScreen(parent);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
