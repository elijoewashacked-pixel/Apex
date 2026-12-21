package com.apex.client.gui;

import com.apex.client.VisualSettings;
import com.apex.client.config.ClientConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

/** Shared look-and-feel controls for the single Apex Neon HUD system. */
public final class ApexNeonHudStyleScreen extends Screen {
    private static final int[] SWATCHES = {
            0xFFFF4FCB, 0xFFFF76A8, 0xFFB56CFF, 0xFF7C6CFF,
            0xFF55D9FF, 0xFF54F2C2, 0xFFFFC46B, 0xFFFFFFFF
    };
    private final Screen parent;
    private int panelX, panelY, panelW, panelH;
    private int dragging = -1;
    private EditBox accentHex;

    public ApexNeonHudStyleScreen(Screen parent) {
        super(Component.literal("Apex Neon HUD Studio"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        panelW = Math.min(520, width - 24);
        panelH = Math.min(500, height - 24);
        panelX = (width - panelW) / 2;
        panelY = (height - panelH) / 2;
        accentHex = new EditBox(font, panelX + 18, panelY + 424, 128, 20,
                Component.literal("Accent hex color"));
        accentHex.setMaxLength(9);
        accentHex.setValue(String.format(java.util.Locale.ROOT, "#%06X",
                VisualSettings.accentColor & 0x00FFFFFF));
        accentHex.setBordered(false);
        accentHex.setTextColor(0xFFEAF3FF);
        addRenderableWidget(accentHex);
    }

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        graphics.fill(0, 0, width, height, 0x7A030611);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
        ApexTheme theme = ApexTheme.current();
        ApexEditorComponents.drawGlassSurface(g, panelX, panelY, panelX + panelW,
                panelY + panelH, 16, 0xE20A1322, 92, 56, VisualSettings.accentColor);
        ApexEditorComponents.drawText(g, font, "APEX  /  NEON HUD STUDIO",
                panelX + 18, panelY + 16, theme.textPrimary(), theme);
        ApexEditorComponents.drawText(g, font, "ONE UNIFIED HUD LANGUAGE  ·  EVERY ELEMENT REMAINS INDIVIDUALLY EDITABLE",
                panelX + 18, panelY + 36, theme.textSecondary(), theme);

        drawToggle(g, mouseX, mouseY, 0, "NEON HUD SYSTEM", VisualSettings.neonHudEnabled,
                panelY + 74);
        drawToggle(g, mouseX, mouseY, 1, "ANIMATED ACCENT", VisualSettings.neonHudDynamic,
                panelY + 111);
        drawToggle(g, mouseX, mouseY, 2, "ALLOW GLASS BACKPLATES", VisualSettings.neonHudBackgrounds,
                panelY + 148);

        ApexEditorComponents.drawText(g, font, "GLOW INTENSITY",
                panelX + 18, panelY + 191, theme.textPrimary(), theme);
        ApexEditorComponents.drawSlider(g, font, "Glow", panelX + 18, panelY + 205,
                panelW - 36, 34, VisualSettings.neonHudGlow, 0.0, 1.0,
                VisualSettings.accentColor, true, inside(mouseX, mouseY, panelX + 18, panelY + 205, panelW - 36, 34));

        ApexEditorComponents.drawText(g, font, "GLOBAL ACCENT COLOR",
                panelX + 18, panelY + 252, theme.textPrimary(), theme);
        drawSwatches(g, mouseX, mouseY, panelY + 270, VisualSettings.accentColor, false);
        ApexEditorComponents.drawText(g, font, "SECONDARY / GRADIENT COLOR",
                panelX + 18, panelY + 308, theme.textPrimary(), theme);
        drawSwatches(g, mouseX, mouseY, panelY + 326, VisualSettings.secondaryColor, true);

        ApexEditorComponents.drawText(g, font, "CROSSHAIR COLOR",
                panelX + 18, panelY + 364, theme.textPrimary(), theme);
        drawSwatches(g, mouseX, mouseY, panelY + 382, VisualSettings.crosshairColor, true);

        ApexEditorComponents.drawText(g, font, "CUSTOM ACCENT HEX  ·  #RRGGBB",
                panelX + 18, panelY + 407, theme.textSecondary(), theme);
        ApexEditorComponents.drawRow(g, panelX + 14, panelY + 420, 138, 28,
                theme, false, false);
        ApexEditorComponents.drawButton(g, font, panelX + 154, panelY + 423,
                66, 22, "APPLY", true, inside(mouseX, mouseY,
                        panelX + 154, panelY + 423, 66, 22), false);
        ApexEditorComponents.drawButton(g, font, panelX + panelW - 84,
                panelY + panelH - 34, 66, 22, "DONE", true, false, true);
        ApexEditorComponents.drawText(g, font, "Changes apply live and autosave.",
                panelX + 18, panelY + panelH - 28, theme.textSecondary(), theme);
        super.render(g, mouseX, mouseY, delta);
    }

    private void drawToggle(GuiGraphics g, int mx, int my, int id, String label,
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

    private void drawSwatches(GuiGraphics g, int mx, int my, int y,
                              int selectedColor, boolean secondary) {
        int gap = 6;
        int x = panelX + 18;
        int width = panelW - 36;
        int cell = (width - gap * (SWATCHES.length - 1)) / SWATCHES.length;
        for (int i = 0; i < SWATCHES.length; i++) {
            int cx = x + i * (cell + gap);
            ApexEditorComponents.drawSwatch(g, cx, y, cell, 18,
                    SWATCHES[i], ApexTheme.current(), selectedColor == SWATCHES[i],
                    inside(mx, my, cx, y, cell, 18));
        }
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (event.button() != GLFW.GLFW_MOUSE_BUTTON_LEFT) return super.mouseClicked(event, doubleClick);
        double mx = event.x(), my = event.y();
        int x = panelX + 18, w = panelW - 36;
        if (inside(mx, my, panelX + 154, panelY + 423, 66, 22)) {
            String value = accentHex.getValue().trim().replace("#", "").replace("0x", "").replace("0X", "");
            try {
                if (value.length() != 6) throw new NumberFormatException("Expected six hexadecimal digits");
                VisualSettings.accentColor = 0xFF000000 | Integer.parseInt(value, 16);
                ClientConfig.save();
                accentHex.setValue(String.format(java.util.Locale.ROOT, "#%06X",
                        VisualSettings.accentColor & 0x00FFFFFF));
            } catch (NumberFormatException ignored) {
                accentHex.setValue("#RRGGBB");
            }
            return true;
        }
        if (inside(mx, my, panelX + panelW - 84, panelY + panelH - 34, 66, 22)) {
            onClose();
            return true;
        }
        if (inside(mx, my, x, panelY + 69, w, 30)) {
            VisualSettings.neonHudEnabled = !VisualSettings.neonHudEnabled;
            ClientConfig.save(); return true;
        }
        if (inside(mx, my, x, panelY + 106, w, 30)) {
            VisualSettings.neonHudDynamic = !VisualSettings.neonHudDynamic;
            ClientConfig.save(); return true;
        }
        if (inside(mx, my, x, panelY + 143, w, 30)) {
            VisualSettings.neonHudBackgrounds = !VisualSettings.neonHudBackgrounds;
            ClientConfig.save(); return true;
        }
        if (inside(mx, my, x, panelY + 205, w, 34)) {
            dragging = 0;
            updateGlow(mx);
            return true;
        }
        for (int row = 0; row < 3; row++) {
            int y = panelY + 270 + row * 56;
            if (!inside(mx, my, x, y, w, 18)) continue;
            int gap = 6;
            int cell = (w - gap * (SWATCHES.length - 1)) / SWATCHES.length;
            for (int i = 0; i < SWATCHES.length; i++) {
                int cx = x + i * (cell + gap);
                if (!inside(mx, my, cx, y, cell, 18)) continue;
                if (row == 0) {
                    VisualSettings.accentColor = SWATCHES[i];
                    accentHex.setValue(String.format(java.util.Locale.ROOT, "#%06X",
                            VisualSettings.accentColor & 0x00FFFFFF));
                } else if (row == 1) VisualSettings.secondaryColor = SWATCHES[i];
                else VisualSettings.crosshairColor = SWATCHES[i];
                ClientConfig.save();
                return true;
            }
        }
        if (super.mouseClicked(event, doubleClick)) return true;
        return inside(mx, my, panelX, panelY, panelW, panelH);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        if (dragging == 0 && event.button() == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            updateGlow(event.x());
            return true;
        }
        return super.mouseDragged(event, dx, dy);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        if (dragging >= 0 && event.button() == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            dragging = -1;
            ClientConfig.save();
            return true;
        }
        return super.mouseReleased(event);
    }

    private void updateGlow(double mouseX) {
        int trackX = panelX + 26;
        int trackW = Math.max(1, panelW - 52);
        VisualSettings.neonHudGlow = (float) Math.max(0.0, Math.min(1.0,
                (mouseX - trackX) / trackW));
    }

    private static boolean inside(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx <= x + w && my >= y && my <= y + h;
    }

    @Override
    public void onClose() {
        ClientConfig.save();
        Minecraft.getInstance().setScreen(parent);
    }

    @Override
    public boolean isPauseScreen() { return false; }
}