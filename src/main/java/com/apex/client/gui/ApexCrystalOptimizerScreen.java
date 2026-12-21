package com.apex.client.gui;

import com.apex.client.ApexCrystalOptimizer;
import com.apex.client.VisualSettings;
import com.apex.client.config.ClientConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

/** Combined tool settings for crystal optimization and resource-pack-aware food previews. */
public final class ApexCrystalOptimizerScreen extends Screen {
    private static final int[] FOOD_COLORS = {
            0xFFFFFFFF, 0xFFFF4FCB, 0xFFFF5C70, 0xFFFFA65C, 0xFFFFD166,
            0xFFB7E65B, 0xFF55D98A, 0xFF55DDEB, 0xFF5C9DFF, 0xFFB68CFF
    };
    private static final String[] FOOD_COLOR_NAMES = {
            "WHITE", "PINK", "RED", "ORANGE", "GOLD",
            "LIME", "GREEN", "CYAN", "BLUE", "PURPLE"
    };

    private final Screen parent;
    private int panelX, panelY, panelW, panelH;

    public ApexCrystalOptimizerScreen(Screen parent) {
        super(Component.literal("Apex Tools Studio"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        panelW = Math.min(560, width - 24);
        panelH = Math.min(430, height - 24);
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
        ApexEditorComponents.drawText(g, font, "APEX  /  TOOLS STUDIO",
                panelX + 20, panelY + 18, theme.textPrimary(), theme);
        ApexEditorComponents.drawText(g, font, "CRYSTAL OPTIMIZER  +  RESOURCE-PACK-AWARE FOOD HUD",
                panelX + 20, panelY + 39, theme.textSecondary(), theme);

        ApexEditorComponents.drawText(g, font, "CRYSTAL OPTIMIZER",
                panelX + 20, panelY + 72, theme.textPrimary(), theme);
        drawToggle(g, mouseX, mouseY, "CRYSTAL SPEED OPTIMIZER",
                VisualSettings.crystalOptimizerEnabled, panelY + 91);
        drawToggle(g, mouseX, mouseY, "KEEP BROKEN CRYSTAL VISIBLE",
                VisualSettings.crystalOptimizerKeepRender, panelY + 125);

        int statusY = panelY + 164;
        ApexEditorComponents.drawRow(g, panelX + 18, statusY, panelW - 36, 42,
                theme, false, false);
        ApexEditorComponents.drawText(g, font, "SERVER POLICY",
                panelX + 30, statusY + 7, theme.textSecondary(), theme);
        String status = ApexCrystalOptimizer.statusText();
        int max = panelW - 190;
        if (font.width(status) > max) status = font.plainSubstrByWidth(status, Math.max(10, max - 6));
        ApexEditorComponents.drawText(g, font, status,
                panelX + 30, statusY + 23,
                ApexCrystalOptimizer.isServerOptedOut() ? 0xFFFF8585 : 0xFF9BE7BD, theme);
        ApexEditorComponents.drawText(g, font,
                "Crystal cleanup stays client-side; compatible server opt-out is always respected.",
                panelX + 20, panelY + 207, theme.textSecondary(), theme);

        ApexEditorComponents.drawText(g, font, "FOOD BAR PREVIEW",
                panelX + 20, panelY + 220, theme.textPrimary(), theme);
        drawToggle(g, mouseX, mouseY, "ENABLE FOOD BAR OVERLAYS",
                VisualSettings.foodHudEnabled, panelY + 238);
        drawToggle(g, mouseX, mouseY, "HELD FOOD RESTORATION PREVIEW",
                VisualSettings.foodHudShowFoodPreview, panelY + 272);
        drawToggle(g, mouseX, mouseY, "SATURATION COVERAGE PREVIEW",
                VisualSettings.foodHudShowSaturation, panelY + 306);

        ApexEditorComponents.drawText(g, font, "FOOD OVERLAY COLOR",
                panelX + 20, panelY + 340, theme.textPrimary(), theme);
        drawFoodColorPalette(g, mouseX, mouseY);
        ApexEditorComponents.drawText(g, font,
                "ACTIVE: " + selectedFoodColorName(),
                panelX + 20, panelY + 384, theme.textSecondary(), theme);

        int buttonY = panelY + panelH - 39;
        ApexEditorComponents.drawButton(g, font, panelX + panelW - 104, buttonY,
                84, 24, "DONE", true,
                inside(mouseX, mouseY, panelX + panelW - 104, buttonY, 84, 24), true);
        super.render(g, mouseX, mouseY, delta);
    }

    private void drawFoodColorPalette(GuiGraphics g, int mouseX, int mouseY) {
        int startX = panelX + 20;
        int y = panelY + 357;
        int step = 29;
        for (int i = 0; i < FOOD_COLORS.length; i++) {
            int x = startX + i * step;
            int color = FOOD_COLORS[i];
            boolean selected = (VisualSettings.foodHudColor & 0x00FFFFFF)
                    == (color & 0x00FFFFFF);
            boolean hovered = inside(mouseX, mouseY, x - 2, y - 2, 24, 22);
            int frame = selected ? VisualSettings.accentColor
                    : hovered ? 0xFF71839D : 0xFF35445A;
            g.fill(x - 2, y - 2, x + 22, y + 20, frame);
            g.fill(x, y, x + 20, y + 18, color);
            if (selected) {
                g.fill(x + 3, y + 15, x + 17, y + 17, 0xFFFFFFFF);
            }
        }
    }

    private String selectedFoodColorName() {
        int selected = VisualSettings.foodHudColor & 0x00FFFFFF;
        for (int i = 0; i < FOOD_COLORS.length; i++) {
            if ((FOOD_COLORS[i] & 0x00FFFFFF) == selected) return FOOD_COLOR_NAMES[i];
        }
        return "CUSTOM";
    }

    private void drawToggle(GuiGraphics g, int mx, int my, String label,
                            boolean enabled, int y) {
        int x = panelX + 18;
        int w = panelW - 36;
        boolean hovered = inside(mx, my, x, y - 5, w, 30);
        ApexEditorComponents.drawRow(g, x, y - 5, w, 30, ApexTheme.current(), hovered, false);
        ApexEditorComponents.drawText(g, font, label, x + 10, y + 5,
                ApexTheme.current().textPrimary(), ApexTheme.current());
        ApexEditorComponents.drawToggle(g, x + w - 51, y - 1, 40, 20,
                ApexTheme.current(), enabled ? 1.0f : 0.0f);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (event.button() != GLFW.GLFW_MOUSE_BUTTON_LEFT) return super.mouseClicked(event, doubleClick);
        double mx = event.x(), my = event.y();
        int x = panelX + 18, w = panelW - 36;

        if (inside(mx, my, x, panelY + 86, w, 30)) {
            VisualSettings.crystalOptimizerEnabled = !VisualSettings.crystalOptimizerEnabled;
            ClientConfig.save();
            return true;
        }
        if (inside(mx, my, x, panelY + 120, w, 30)) {
            VisualSettings.crystalOptimizerKeepRender = !VisualSettings.crystalOptimizerKeepRender;
            ClientConfig.save();
            return true;
        }
        if (inside(mx, my, x, panelY + 233, w, 30)) {
            VisualSettings.foodHudEnabled = !VisualSettings.foodHudEnabled;
            ClientConfig.save();
            return true;
        }
        if (inside(mx, my, x, panelY + 267, w, 30)) {
            VisualSettings.foodHudShowFoodPreview = !VisualSettings.foodHudShowFoodPreview;
            ClientConfig.save();
            return true;
        }
        if (inside(mx, my, x, panelY + 301, w, 30)) {
            VisualSettings.foodHudShowSaturation = !VisualSettings.foodHudShowSaturation;
            ClientConfig.save();
            return true;
        }

        int paletteX = panelX + 20;
        int paletteY = panelY + 355;
        for (int i = 0; i < FOOD_COLORS.length; i++) {
            int swatchX = paletteX + i * 29;
            if (inside(mx, my, swatchX - 2, paletteY - 2, 24, 22)) {
                VisualSettings.foodHudColor = FOOD_COLORS[i];
                ClientConfig.save();
                return true;
            }
        }

        int buttonY = panelY + panelH - 39;
        if (inside(mx, my, panelX + panelW - 104, buttonY, 84, 24)) {
            onClose();
            return true;
        }
        return inside(mx, my, panelX, panelY, panelW, panelH)
                || super.mouseClicked(event, doubleClick);
    }

    @Override
    public void onClose() {
        ClientConfig.save();
        Minecraft.getInstance().setScreen(parent);
    }

    private static boolean inside(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx <= x + w && my >= y && my <= y + h;
    }
}
