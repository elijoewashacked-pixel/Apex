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
        int size = Math.round(VisualSettings.crosshairSize);
        int color = VisualSettings.accentColor;
        switch (VisualSettings.crosshairStyle) {
            case 0 -> {
                drawOutlinedRect(graphics, centerX - 1, centerY - 1,
                        centerX + 2, centerY + 2, color);
            }
            case 1 -> {
                int gap = 2;
                drawOutlinedRect(graphics, centerX - gap - size, centerY - 1,
                        centerX - gap, centerY + 1, color);
                drawOutlinedRect(graphics, centerX + gap, centerY - 1,
                        centerX + gap + size, centerY + 1, color);
                drawOutlinedRect(graphics, centerX - 1, centerY - gap - size,
                        centerX + 1, centerY - gap, color);
                drawOutlinedRect(graphics, centerX - 1, centerY + gap,
                        centerX + 1, centerY + gap + size, color);
            }
            case 2 -> {
                for (int[] point : RING_POINTS) {
                    int offsetX = Math.round(point[0] * size / 10.0f);
                    int offsetY = Math.round(point[1] * size / 10.0f);
                    drawOutlinedRect(graphics, centerX + offsetX - 1, centerY + offsetY - 1,
                            centerX + offsetX + 1, centerY + offsetY + 1, color);
                }
            }
            default -> {
                int thickness = 2;
                drawOutlinedRect(graphics, centerX - size, centerY - size,
                        centerX + size + 1, centerY - size + thickness, color);
                drawOutlinedRect(graphics, centerX - size, centerY + size - thickness + 1,
                        centerX + size + 1, centerY + size + 1, color);
                drawOutlinedRect(graphics, centerX - size, centerY - size,
                        centerX - size + thickness, centerY + size + 1, color);
                drawOutlinedRect(graphics, centerX + size - thickness + 1, centerY - size,
                        centerX + size + 1, centerY + size + 1, color);
            }
        }
    }

    private static void drawOutlinedRect(GuiGraphics graphics,
                                         int x1, int y1, int x2, int y2, int color) {
        graphics.fill(x1 - 1, y1 - 1, x2 + 1, y2 + 1, 0xD9000000);
        graphics.fill(x1, y1, x2, y2, color);
    }
}
