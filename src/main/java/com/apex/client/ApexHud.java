package com.apex.client;

import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.Identifier;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public final class ApexHud {
    private static float visibility;
    private static long lastFrameNanos;

    private ApexHud() {}

    public static void register() {
        HudElementRegistry.addLast(
                Identifier.fromNamespaceAndPath("apex", "visual_hud"),
                ApexHud::render
        );
    }

    private static void render(GuiGraphics graphics, net.minecraft.client.DeltaTracker tickCounter) {
        Minecraft client = Minecraft.getInstance();
        if (client.player == null) {
            visibility = 0.0f;
            lastFrameNanos = 0L;
            return;
        }

        long now = System.nanoTime();
        float delta = lastFrameNanos == 0L ? 0.016f
                : Math.max(0.0f, Math.min(0.05f, (now - lastFrameNanos) / 1_000_000_000.0f));
        lastFrameNanos = now;

        boolean shouldShow = VisualSettings.hudEnabled && !client.options.hideGui;
        if (!VisualSettings.hudFade || VisualSettings.reducedMotion) {
            visibility = shouldShow ? 1.0f : 0.0f;
        } else {
            float duration = shouldShow ? 0.22f : 0.28f;
            float step = delta / duration;
            visibility = shouldShow ? Math.min(1.0f, visibility + step) : Math.max(0.0f, visibility - step);
        }
        if (visibility <= 0.005f) return;

        List<String> lines = new ArrayList<>(2);
        if (VisualSettings.hudShowFps) lines.add("FPS  " + client.getFps());
        if (VisualSettings.hudShowCoordinates) {
            lines.add(String.format(Locale.ROOT, "XYZ  %.1f  /  %.1f  /  %.1f",
                    client.player.getX(), client.player.getY(), client.player.getZ()));
        }
        if (lines.isEmpty()) return;

        graphics.pose().pushPose();
        graphics.pose().translate(VisualSettings.hudX, VisualSettings.hudY, 0.0f);
        graphics.pose().scale(VisualSettings.hudScale, VisualSettings.hudScale, 1.0f);

        int maxWidth = 0;
        for (String line : lines) maxWidth = Math.max(maxWidth, client.font.width(line));
        int rowHeight = client.font.lineHeight + 5;
        int totalHeight = lines.size() * rowHeight + 8;

        if (VisualSettings.hudBackground) {
            int backgroundAlpha = Math.round(VisualSettings.hudOpacity * visibility * 210.0f);
            int surface = withAlpha(0xFF0A1422, backgroundAlpha);
            int rim = withAlpha(VisualSettings.accentColor, Math.round(visibility * 120.0f));
            graphics.fill(-7, -5, maxWidth + 22, totalHeight, surface);
            graphics.fill(-7, -5, maxWidth + 22, -3, withAlpha(0xFFFFFFFF, Math.round(visibility * 54.0f)));
            graphics.fill(-7, -5, -5, totalHeight, rim);
            graphics.fill(-7, totalHeight - 1, maxWidth + 22, totalHeight, withAlpha(0xFFFFFFFF, Math.round(visibility * 24.0f)));
        }

        float phase = now / 5_000_000_000.0f;
        for (int i = 0; i < lines.size(); i++) {
            int color = VisualSettings.hudDynamicColor
                    ? blend(VisualSettings.accentColor, VisualSettings.secondaryColor,
                            0.5f + 0.5f * (float) Math.sin(phase + i * 0.65f))
                    : VisualSettings.accentColor;
            color = withAlpha(color, Math.round(visibility * 255.0f));
            int y = i * rowHeight;
            graphics.drawString(client.font, lines.get(i), 2, y + 1, 0x99000000, false);
            graphics.drawString(client.font, lines.get(i), 1, y, color, false);
        }

        graphics.pose().popPose();
    }

    private static int blend(int from, int to, float amount) {
        float t = Math.max(0.0f, Math.min(1.0f, amount));
        int r = Math.round(((from >> 16) & 255) * (1.0f - t) + ((to >> 16) & 255) * t);
        int g = Math.round(((from >> 8) & 255) * (1.0f - t) + ((to >> 8) & 255) * t);
        int b = Math.round((from & 255) * (1.0f - t) + (to & 255) * t);
        return 0xFF000000 | (r << 16) | (g << 8) | b;
    }

    private static int withAlpha(int color, int alpha) {
        return (Math.max(0, Math.min(255, alpha)) << 24) | (color & 0x00FFFFFF);
    }
}