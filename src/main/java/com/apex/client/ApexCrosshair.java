package com.apex.client;

import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.Identifier;

/** Optional theme-aware replacement for Minecraft's vanilla crosshair. */
public final class ApexCrosshair {
    private static final int[][] RING_POINTS = {
            {0, -10}, {4, -9}, {7, -7}, {9, -4},
            {10, 0}, {9, 4}, {7, 7}, {4, 9},
            {0, 10}, {-4, 9}, {-7, 7}, {-9, 4},
            {-10, 0}, {-9, -4}, {-7, -7}, {-4, -9}
    };

    private ApexCrosshair() {}

    public static void register() {
        HudElementRegistry.addLast(
                Identifier.fromNamespaceAndPath("apex", "custom_crosshair"),
                (graphics, tickCounter) -> render(graphics)
        );
    }

    private static void render(GuiGraphics graphics) {
        Minecraft client = Minecraft.getInstance();
        if (!VisualSettings.customCrosshairEnabled || client.player == null
                || client.screen != null || client.options.hideGui) {
            return;
        }
        drawPreview(graphics,
                client.getWindow().getGuiScaledWidth() / 2,
                client.getWindow().getGuiScaledHeight() / 2);
    }

    /** Shared by the in-game renderer and the HUD editor preview. */
    public static void drawPreview(GuiGraphics graphics, int centerX, int centerY) {
        if (VisualSettings.crosshairPixelMode) {
            drawPixelPreview(graphics, centerX, centerY);
            return;
        }
        int size = Math.round(VisualSettings.crosshairSize);
        int gap = Math.round(VisualSettings.crosshairGap);
        int thickness = Math.max(1, Math.round(VisualSettings.crosshairThickness));
        int color = VisualSettings.crosshairColor;
        int alpha = Math.round(VisualSettings.crosshairOpacity * 255.0f);
        switch (VisualSettings.crosshairStyle) {
            case 0 -> {
                drawOutlinedRect(graphics, centerX - thickness, centerY - thickness,
                        centerX + thickness + 1, centerY + thickness + 1, color, alpha);
            }
            case 1 -> {
                drawOutlinedRect(graphics, centerX - gap - size, centerY - thickness / 2,
                        centerX - gap, centerY + (thickness + 1) / 2, color, alpha);
                drawOutlinedRect(graphics, centerX + gap, centerY - thickness / 2,
                        centerX + gap + size, centerY + (thickness + 1) / 2, color, alpha);
                drawOutlinedRect(graphics, centerX - thickness / 2, centerY - gap - size,
                        centerX + (thickness + 1) / 2, centerY - gap, color, alpha);
                drawOutlinedRect(graphics, centerX - thickness / 2, centerY + gap,
                        centerX + (thickness + 1) / 2, centerY + gap + size, color, alpha);
            }
            case 2 -> {
                for (int[] point : RING_POINTS) {
                    int offsetX = Math.round(point[0] * size / 10.0f);
                    int offsetY = Math.round(point[1] * size / 10.0f);
                    drawOutlinedRect(graphics, centerX + offsetX - thickness / 2,
                            centerY + offsetY - thickness / 2,
                            centerX + offsetX + (thickness + 1) / 2,
                            centerY + offsetY + (thickness + 1) / 2, color, alpha);
                }
            }
            default -> {
                int half = size;
                int inner = Math.max(1, thickness);
                drawOutlinedRect(graphics, centerX - half, centerY - half,
                        centerX + half + 1, centerY - half + inner, color, alpha);
                drawOutlinedRect(graphics, centerX - half, centerY + half - inner + 1,
                        centerX + half + 1, centerY + half + 1, color, alpha);
                drawOutlinedRect(graphics, centerX - half, centerY - half,
                        centerX - half + inner, centerY + half + 1, color, alpha);
                drawOutlinedRect(graphics, centerX + half - inner + 1, centerY - half,
                        centerX + half + 1, centerY + half + 1, color, alpha);
            }
        }
    }

    public static void drawPixelPreview(GuiGraphics graphics, int centerX, int centerY) {
        int pixelSize = Math.max(1, Math.round(VisualSettings.crosshairPixelScale));
        int startX = centerX - 8 * pixelSize;
        int startY = centerY - 8 * pixelSize;
        int[] pixels = VisualSettings.crosshairPixelColors;
        int opacity = Math.round(VisualSettings.crosshairPixelOpacity
                * VisualSettings.crosshairOpacity * 255.0f);
        for (int y = 0; y < 16; y++) {
            for (int x = 0; x < 16; x++) {
                int color = pixels[y * 16 + x];
                if ((color >>> 24) == 0) continue;
                int alpha = Math.round(((color >>> 24) & 255) * (opacity / 255.0f));
                if (alpha <= 0) continue;
                graphics.fill(startX + x * pixelSize, startY + y * pixelSize,
                        startX + (x + 1) * pixelSize, startY + (y + 1) * pixelSize,
                        (alpha << 24) | (color & 0x00FFFFFF));
            }
        }
    }

    private static void drawOutlinedRect(GuiGraphics graphics,
                                         int x1, int y1, int x2, int y2,
                                         int color, int alpha) {
        int outlineAlpha = Math.round(alpha * 0.72f);
        graphics.fill(x1 - 1, y1 - 1, x2 + 1, y2 + 1,
                (outlineAlpha << 24) | 0x000000);
        graphics.fill(x1, y1, x2, y2,
                (alpha << 24) | (color & 0x00FFFFFF));
    }
}
