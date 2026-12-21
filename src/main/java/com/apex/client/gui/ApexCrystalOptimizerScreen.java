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

        ApexEditorComponents.drawText(g, font,
                "Uses the active pack's hud/food sprites; no vanilla-only icon art is bundled.",
                panelX + 20, panelY + 345, theme.textSecondary(), theme);

        int buttonY = panelY + panelH - 39;
        ApexEditorComponents.drawButton(g, font, panelX + panelW - 104, buttonY,
                84, 24, "DONE", true,
                inside(mouseX, mouseY, panelX + panelW - 104, buttonY, 84, 24), true);
        super.render(g, mouseX, mouseY, delta);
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
