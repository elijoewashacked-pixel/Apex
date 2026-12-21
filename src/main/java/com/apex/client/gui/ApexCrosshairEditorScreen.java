package com.apex.client.gui;

import com.apex.client.ApexCrosshair;
import com.apex.client.VisualSettings;
import com.apex.client.config.ClientConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.Deque;

/** Real 16x16 crosshair bitmap editor with stroke-level undo and live preview. */
public final class ApexCrosshairEditorScreen extends Screen {
    private static final int GRID = 16;
    private static final int[] PALETTE = {
            0xFFFFFFFF, 0xFFFF4FA8, 0xFF54C8FF, 0xFF5BDD93,
            0xFFFFB84D, 0xFFFF5D63, 0xFFB18CFF, 0xFFFFFF67
    };
    private static final int MAX_HISTORY = 64;
    private record Rect(int x, int y, int w, int h) {}
    private record PixelSnapshot(int[] colors, float scale, float opacity,
                                 int brushColor, boolean pixelMode, boolean enabled) {
        private PixelSnapshot {
            colors = colors.clone();
        }
    }
    private enum Slider { NONE, SCALE, OPACITY }

    private final Screen parent;
    private final String initialSnapshot;
    private final Deque<PixelSnapshot> undo = new ArrayDeque<>();
    private final Deque<PixelSnapshot> redo = new ArrayDeque<>();
    private int panelX, panelY, panelW, panelH;
    private int gridX, gridY, cellSize, previewX, previewY;
    private Rect clearRect, resetRect, saveRect, cancelRect;
    private Rect scaleRect, opacityRect;
    private PixelSnapshot strokeStart;
    private boolean strokeChanged;
    private Slider draggingSlider = Slider.NONE;

    public ApexCrosshairEditorScreen(Screen parent) {
        super(Component.literal("Apex Pixel Crosshair"));
        this.parent = parent;
        this.initialSnapshot = ClientConfig.captureSnapshot();
    }

    @Override
    protected void init() {
        panelW = Math.min(680, width - 20);
        panelH = Math.min(520, height - 20);
        panelX = (width - panelW) / 2;
        panelY = (height - panelH) / 2;
        int widthLimitedCell = Math.max(5, (panelW - 224) / GRID);
        int heightLimitedCell = Math.max(5, (panelH - 150) / GRID);
        cellSize = Math.max(5, Math.min(15, Math.min(widthLimitedCell, heightLimitedCell)));
        gridX = panelX + 24;
        gridY = panelY + 94;
        previewX = gridX + GRID * cellSize + 22;
        previewY = panelY + 150;
        int previewWidth = Math.max(1, panelX + panelW - 18 - previewX + 12);
        int footerY = panelY + panelH - 48;
        if (panelW >= 436) {
            clearRect = new Rect(panelX + 24, footerY, 82, 26);
            resetRect = new Rect(panelX + 114, footerY, 144, 26);
            saveRect = new Rect(panelX + panelW - 170, footerY, 72, 26);
            cancelRect = new Rect(panelX + panelW - 90, footerY, 66, 26);
        } else {
            int usableButtonWidth = Math.max(4, panelW - 72);
            float buttonScale = Math.min(1.0f, usableButtonWidth / 364.0f);
            int clearWidth = Math.max(1, Math.round(82 * buttonScale));
            int resetWidth = Math.max(1, Math.round(144 * buttonScale));
            int saveWidth = Math.max(1, Math.round(72 * buttonScale));
            int cancelWidth = Math.max(1, Math.round(66 * buttonScale));
            int nextX = panelX + 24;
            clearRect = new Rect(nextX, footerY, clearWidth, 26);
            nextX += clearWidth + 8;
            resetRect = new Rect(nextX, footerY, resetWidth, 26);
            nextX += resetWidth + 8;
            saveRect = new Rect(nextX, footerY, saveWidth, 26);
            nextX += saveWidth + 8;
            cancelRect = new Rect(nextX, footerY, cancelWidth, 26);
        }
        scaleRect = new Rect(previewX, panelY + 345, previewWidth, 36);
        opacityRect = new Rect(previewX, panelY + 390, previewWidth, 36);
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float delta) {
        // The world remains visible behind this editing surface.
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
        ApexTheme theme = ApexTheme.current();
        ApexEditorComponents.drawGlassSurface(g, panelX, panelY, panelX + panelW,
                panelY + panelH, 16, 0xE00A1422, 72, 46, VisualSettings.accentColor);
        ApexEditorComponents.drawTextScaled(g, font, "PIXEL CROSSHAIR EDITOR",
                panelX + 22, panelY + 16, 1.18f, theme.textPrimary(), theme);
        ApexEditorComponents.drawText(g, font, "16 × 16 PIXEL GRID  ·  LEFT PAINT  ·  RIGHT ERASE  ·  CTRL+Z / CTRL+Y",
                panelX + 22, panelY + 39, theme.textSecondary(), theme);

        drawGrid(g, mouseX, mouseY);
        drawPalette(g, mouseX, mouseY);

        ApexEditorComponents.drawText(g, font, "LIVE PREVIEW",
                previewX, panelY + 110, theme.textPrimary(), theme);
        int previewWidth = scaleRect.w();
        ApexEditorComponents.drawCard(g, previewX - 12, previewY - 12,
                previewWidth, 172, theme, false, false);
        ApexCrosshair.drawPixelPreview(g, previewX + previewWidth / 2,
                previewY + 68);

        ApexEditorComponents.drawSlider(g, font, "PIXEL SCALE",
                scaleRect.x(), scaleRect.y(), scaleRect.w(), scaleRect.h(),
                VisualSettings.crosshairPixelScale, 1.0, 6.0,
                theme, VisualSettings.accentColor, VisualSettings.secondaryColor, true,
                contains(mouseX, mouseY, scaleRect));
        ApexEditorComponents.drawSlider(g, font, "CROSSHAIR OPACITY",
                opacityRect.x(), opacityRect.y(), opacityRect.w(), opacityRect.h(),
                VisualSettings.crosshairPixelOpacity, 0.0, 1.0,
                theme, VisualSettings.accentColor, VisualSettings.secondaryColor, true,
                contains(mouseX, mouseY, opacityRect));

        drawButton(g, clearRect, "CLEAR", false);
        drawButton(g, resetRect, "RESET PIXELS", false);
        drawButton(g, saveRect, "SAVE", true);
        drawButton(g, cancelRect, "CANCEL", false);
        String footerHint = "SAVE applies edits  ·  CANCEL restores the previous crosshair.";
        int footerHintX = panelW >= 436 ? panelX + 270 : panelX + 24;
        int footerHintWidth = panelW >= 436 ? panelW - 300 : panelW - 48;
        if (font.width(footerHint) > footerHintWidth) {
            footerHint = font.plainSubstrByWidth(footerHint, Math.max(1, footerHintWidth));
        }
        ApexEditorComponents.drawText(g, font, footerHint,
                footerHintX, panelY + panelH - 68, theme.textMuted(), theme);
    }

    private void drawGrid(GuiGraphics g, int mouseX, int mouseY) {
        int side = cellSize * GRID;
        g.fill(gridX - 3, gridY - 3, gridX + side + 3, gridY + side + 3, 0xAA08111C);
        for (int row = 0; row < GRID; row++) {
            for (int col = 0; col < GRID; col++) {
                int x = gridX + col * cellSize;
                int y = gridY + row * cellSize;
                int index = row * GRID + col;
                int checker = ((row + col) & 1) == 0 ? 0xFF1B2A39 : 0xFF223447;
                g.fill(x, y, x + cellSize - 1, y + cellSize - 1, checker);
                int color = VisualSettings.crosshairPixelColors[index];
                if ((color >>> 24) != 0) {
                    g.fill(x + 1, y + 1, x + cellSize - 2, y + cellSize - 2, color);
                }
                if (mouseX >= x && mouseX < x + cellSize && mouseY >= y && mouseY < y + cellSize) {
                    g.fill(x, y, x + cellSize - 1, y + 1, 0xAAFFFFFF);
                    g.fill(x, y + cellSize - 2, x + cellSize - 1, y + cellSize - 1, 0xAAFFFFFF);
                }
            }
        }
    }

    private void drawPalette(GuiGraphics g, int mouseX, int mouseY) {
        ApexEditorComponents.drawText(g, font, "BRUSH COLOR",
                previewX, panelY + 220, ApexTheme.current().textPrimary(), ApexTheme.current());
        int swatchW = Math.max(18, Math.min(28, (scaleRect.w() - 18) / 4));
        int swatchH = 24;
        for (int i = 0; i < PALETTE.length; i++) {
            int col = i % 4, row = i / 4;
            int x = previewX + col * (swatchW + 6);
            int y = panelY + 244 + row * (swatchH + 8);
            ApexEditorComponents.drawSwatch(g, x, y, swatchW, swatchH, PALETTE[i],
                    ApexTheme.current(), (PALETTE[i] == VisualSettings.crosshairPixelBrushColor), 
                    contains(mouseX, mouseY, new Rect(x, y, swatchW, swatchH)));
        }
    }

    private void drawButton(GuiGraphics g, Rect r, String label, boolean primary) {
        ApexEditorComponents.drawPill(g, font, r.x(), r.y(), r.w(), r.h(),
                label, primary, VisualSettings.accentColor);
    }

    private void paintAt(double mouseX, double mouseY, boolean erase) {
        if (mouseX < gridX || mouseY < gridY
                || mouseX >= gridX + GRID * cellSize || mouseY >= gridY + GRID * cellSize) return;
        int col = (int) ((mouseX - gridX) / cellSize);
        int row = (int) ((mouseY - gridY) / cellSize);
        int index = row * GRID + col;
        int next = erase ? 0 : withAlpha(VisualSettings.crosshairPixelBrushColor,
                Math.round(VisualSettings.crosshairPixelOpacity * 255.0f));
        if (VisualSettings.crosshairPixelColors[index] != next) {
            VisualSettings.crosshairPixelColors[index] = next;
            strokeChanged = true;
        }
    }

    private PixelSnapshot snapshot() {
        return new PixelSnapshot(VisualSettings.crosshairPixelColors,
                VisualSettings.crosshairPixelScale, VisualSettings.crosshairPixelOpacity,
                VisualSettings.crosshairPixelBrushColor, VisualSettings.crosshairPixelMode,
                VisualSettings.customCrosshairEnabled);
    }

    private void restore(PixelSnapshot state) {
        VisualSettings.crosshairPixelColors = state.colors().clone();
        VisualSettings.crosshairPixelScale = state.scale();
        VisualSettings.crosshairPixelOpacity = state.opacity();
        VisualSettings.crosshairPixelBrushColor = state.brushColor();
        VisualSettings.crosshairPixelMode = state.pixelMode();
        VisualSettings.customCrosshairEnabled = state.enabled();
        VisualSettings.sanitize();
    }

    private void pushUndo(PixelSnapshot previous) {
        undo.addLast(previous);
        while (undo.size() > MAX_HISTORY) undo.removeFirst();
        redo.clear();
    }

    private void beginStroke() {
        strokeStart = snapshot();
        strokeChanged = false;
    }

    private void finishStroke() {
        if (strokeStart != null && strokeChanged) {
            pushUndo(strokeStart);
            ClientConfig.save();
        }
        strokeStart = null;
        strokeChanged = false;
    }

    private void beginSlider(Slider slider) {
        draggingSlider = slider;
        strokeStart = snapshot();
        strokeChanged = false;
    }

    private void finishSlider() {
        if (draggingSlider == Slider.NONE) return;
        if (strokeChanged && strokeStart != null) pushUndo(strokeStart);
        draggingSlider = Slider.NONE;
        strokeStart = null;
        strokeChanged = false;
        ClientConfig.save();
    }

    private void undoEdit() {
        if (undo.isEmpty()) return;
        redo.addLast(snapshot());
        restore(undo.removeLast());
        ClientConfig.save();
    }

    private void redoEdit() {
        if (redo.isEmpty()) return;
        undo.addLast(snapshot());
        while (undo.size() > MAX_HISTORY) undo.removeFirst();
        restore(redo.removeLast());
        ClientConfig.save();
    }

    private void updateSlider(Rect rect, boolean scale, double mouseX) {
        double amount = Math.max(0.0, Math.min(1.0,
                (mouseX - rect.x() - 9.0) / Math.max(1.0, rect.w() - 18.0)));
        float previousScale = VisualSettings.crosshairPixelScale;
        float previousOpacity = VisualSettings.crosshairPixelOpacity;
        if (scale) VisualSettings.crosshairPixelScale = (float) (1.0 + amount * 5.0);
        else VisualSettings.crosshairPixelOpacity = (float) amount;
        strokeChanged |= previousScale != VisualSettings.crosshairPixelScale
                || previousOpacity != VisualSettings.crosshairPixelOpacity;
        VisualSettings.sanitize();
    }

    private static int withAlpha(int color, int alpha) {
        return (Math.max(0, Math.min(255, alpha)) << 24) | (color & 0x00FFFFFF);
    }

    private static boolean contains(double x, double y, Rect r) {
        return x >= r.x() && x <= r.x() + r.w() && y >= r.y() && y <= r.y() + r.h();
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        double mx = event.x(), my = event.y();
        if (contains(mx, my, cancelRect)) {
            finishStroke();
            finishSlider();
            ClientConfig.restoreSnapshot(initialSnapshot);
            Minecraft.getInstance().setScreen(parent);
            return true;
        }
        if (contains(mx, my, saveRect)) {
            finishStroke();
            finishSlider();
            VisualSettings.customCrosshairEnabled = true;
            VisualSettings.crosshairPixelMode = true;
            ClientConfig.save();
            Minecraft.getInstance().setScreen(parent);
            return true;
        }
        if (event.button() == GLFW.GLFW_MOUSE_BUTTON_LEFT && contains(mx, my, clearRect)) {
            beginStroke();
            Arrays.fill(VisualSettings.crosshairPixelColors, 0);
            strokeChanged = true;
            finishStroke();
            return true;
        }
        if (event.button() == GLFW.GLFW_MOUSE_BUTTON_LEFT && contains(mx, my, resetRect)) {
            beginStroke();
            VisualSettings.resetCrosshairPixels();
            strokeChanged = true;
            finishStroke();
            return true;
        }
        int swatchW = Math.max(18, Math.min(28, (panelW - 425) / 4));
        int swatchH = 24;
        for (int i = 0; i < PALETTE.length; i++) {
            int col = i % 4, row = i / 4;
            int x = previewX + col * (swatchW + 6);
            int y = panelY + 244 + row * (swatchH + 8);
            if (event.button() == GLFW.GLFW_MOUSE_BUTTON_LEFT
                    && contains(mx, my, new Rect(x, y, swatchW, swatchH))) {
                pushUndo(snapshot());
                VisualSettings.crosshairPixelBrushColor = PALETTE[i];
                ClientConfig.save();
                return true;
            }
        }
        if (event.button() == GLFW.GLFW_MOUSE_BUTTON_LEFT && contains(mx, my, scaleRect)) {
            beginSlider(Slider.SCALE);
            updateSlider(scaleRect, true, mx);
            return true;
        }
        if (event.button() == GLFW.GLFW_MOUSE_BUTTON_LEFT && contains(mx, my, opacityRect)) {
            beginSlider(Slider.OPACITY);
            updateSlider(opacityRect, false, mx);
            return true;
        }
        if (event.button() == GLFW.GLFW_MOUSE_BUTTON_LEFT
                || event.button() == GLFW.GLFW_MOUSE_BUTTON_RIGHT) {
            if (mx >= gridX && mx < gridX + GRID * cellSize
                    && my >= gridY && my < gridY + GRID * cellSize) {
                beginStroke();
                paintAt(mx, my, event.button() == GLFW.GLFW_MOUSE_BUTTON_RIGHT);
                return true;
            }
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double deltaX, double deltaY) {
        if (draggingSlider != Slider.NONE) {
            Rect active = draggingSlider == Slider.SCALE ? scaleRect : opacityRect;
            updateSlider(active, draggingSlider == Slider.SCALE, event.x());
            return true;
        }
        if (strokeStart != null) {
            paintAt(event.x(), event.y(), event.button() == GLFW.GLFW_MOUSE_BUTTON_RIGHT);
            return true;
        }
        return super.mouseDragged(event, deltaX, deltaY);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        if (draggingSlider != Slider.NONE) {
            finishSlider();
            return true;
        }
        if (strokeStart != null) {
            finishStroke();
            return true;
        }
        return super.mouseReleased(event);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        boolean ctrl = (event.modifiers() & GLFW.GLFW_MOD_CONTROL) != 0;
        boolean shift = (event.modifiers() & GLFW.GLFW_MOD_SHIFT) != 0;
        if (ctrl && event.key() == GLFW.GLFW_KEY_Z) {
            if (draggingSlider != Slider.NONE) finishSlider();
            if (strokeStart != null) finishStroke();
            if (shift) redoEdit(); else undoEdit();
            return true;
        }
        if (ctrl && event.key() == GLFW.GLFW_KEY_Y) {
            if (draggingSlider != Slider.NONE) finishSlider();
            if (strokeStart != null) finishStroke();
            redoEdit();
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public void onClose() {
        if (draggingSlider != Slider.NONE) finishSlider();
        if (strokeStart != null) finishStroke();
        ClientConfig.restoreSnapshot(initialSnapshot);
        Minecraft.getInstance().setScreen(parent);
    }

    @Override
    public boolean isPauseScreen() { return false; }
}
