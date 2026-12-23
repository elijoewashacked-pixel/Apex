package com.apex.client;

import com.apex.client.module.Module;
import com.apex.client.module.ModuleCategory;
import com.apex.client.module.ModuleRegistry;
import com.apex.client.performance.PerformanceController;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.Identifier;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

public final class ApexHud {
    private static final Map<String, Float> MODULE_PROGRESS = new HashMap<>();
    private ApexHud() {}

    public static void register() {
        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("apex", "active_modules"), ApexHud::render);
    }

    private static void render(GuiGraphics graphics, net.minecraft.client.DeltaTracker tickCounter) {
        Minecraft client = Minecraft.getInstance();
        PerformanceController.recordFrame();
        if (client.options.hideGui || client.player == null) return;

        if (ModuleRegistry.hudVisible) {
            long now = System.nanoTime();
            boolean updateAnimation = PerformanceController.shouldUpdateHudAnimations(now);
            if (!ModuleRegistry.hudAnimations) {
                MODULE_PROGRESS.clear();
                for (Module module : ModuleRegistry.all()) {
                    if (module.category() != ModuleCategory.PERFORMANCE && module.enabled())
                        MODULE_PROGRESS.put(module.name(), 1.0f);
                }
            } else if (updateAnimation) {
                for (Module module : ModuleRegistry.all()) {
                    if (module.category() == ModuleCategory.PERFORMANCE) continue;
                    float old = MODULE_PROGRESS.getOrDefault(module.name(), 0.0f);
                    float target = module.enabled() ? 1.0f : 0.0f;
                    float next = old < target ? Math.min(target, old + 0.25f) : Math.max(target, old - 0.25f);
                    if (next > 0.008f) MODULE_PROGRESS.put(module.name(), next);
                    else MODULE_PROGRESS.remove(module.name());
                }
            }

            float scale = Math.max(0.60f, Math.min(1.50f, ModuleRegistry.hudScale));
            graphics.pose().pushMatrix();
            graphics.pose().translate((float) ModuleRegistry.hudX, (float) ModuleRegistry.hudY);
            graphics.pose().scale(scale, scale);
            int style = Math.max(0, Math.min(3, ModuleRegistry.hudStyle));
            int accent = ModuleRegistry.hudAccentColor | 0xFF000000;
            int x = 0, y = 0;
            float pulse = 0.78f + 0.22f * (float) (0.5 + 0.5 * Math.sin(now / 360_000_000.0));
            int headerWidth = style == 3 ? 108 : 146;
            int headerHeight = style == 3 ? 18 : 23;
            if (style == 1) {
                graphics.drawString(client.font, "APEX", x + 2, y + 2, accent, false);
                graphics.drawString(client.font, "ACTIVE MODULES", x + 45, y + 2, 0xFFD4DCE7, false);
            } else if (style == 2) {
                graphics.fill(x - 2, y - 2, x + headerWidth + 2, y + headerHeight + 2, withAlpha(accent, (int) (46 * pulse)));
                graphics.fill(x, y, x + headerWidth, y + headerHeight, 0xD90A101B);
                border(graphics, x, y, x + headerWidth, y + headerHeight, withAlpha(accent, (int) (235 * pulse)));
                graphics.drawString(client.font, "APEX CLIENT", x + 8, y + 7, accent, false);
            } else if (style == 3) {
                graphics.fill(x, y, x + headerWidth, y + headerHeight, 0xAA0A101B);
                graphics.fill(x, y, x + 2, y + headerHeight, accent);
                graphics.drawString(client.font, "APEX  /  LIVE", x + 8, y + 5, 0xFFF0F5FA, false);
            } else {
                graphics.fill(x, y, x + headerWidth, y + headerHeight, 0xC90A101B);
                graphics.fill(x, y, x + 3, y + headerHeight, accent);
                graphics.drawString(client.font, "APEX", x + 10, y + 7, accent, false);
                graphics.drawString(client.font, "CLIENT  /  ACTIVE", x + 52, y + 7, 0xFFD4DCE7, false);
            }
            y += headerHeight + 5;
            int bottom = (int) ((client.getWindow().getGuiScaledHeight() - 18 - ModuleRegistry.hudY) / scale);
            for (Module module : ModuleRegistry.all()) {
                if (module.category() == ModuleCategory.PERFORMANCE) continue;
                float progress = MODULE_PROGRESS.getOrDefault(module.name(), 0.0f);
                if (progress <= 0.008f) continue;
                int labelWidth = client.font.width(module.name());
                int rowWidth = Math.min(190, labelWidth + (style == 3 ? 10 : 20));
                int rowHeight = style == 3 ? 13 : 17;
                int slideX = x - (int) ((1.0f - progress) * 24.0f);
                int rowAlpha = Math.max(0, Math.min(220, (int) (205 * progress)));
                int textColor = withAlpha(0xFFF3F6FB, (int) (255 * progress));
                int accentColor = withAlpha(accent, (int) (255 * progress));
                if (style == 0) {
                    graphics.fill(slideX, y, slideX + rowWidth, y + rowHeight, withAlpha(0xB90A101B, rowAlpha));
                    graphics.fill(slideX, y, slideX + 2, y + rowHeight, accentColor);
                    graphics.drawString(client.font, module.name(), slideX + 8, y + 4, textColor, false);
                } else if (style == 1) {
                    graphics.fill(slideX, y + 3, slideX + 3, y + 12, accentColor);
                    graphics.drawString(client.font, module.name(), slideX + 8, y + 3, textColor, false);
                } else if (style == 2) {
                    graphics.fill(slideX - 1, y - 1, slideX + rowWidth + 1, y + rowHeight + 1, withAlpha(accent, (int) (45 * progress)));
                    graphics.fill(slideX, y, slideX + rowWidth, y + rowHeight, withAlpha(0xE009101B, rowAlpha));
                    border(graphics, slideX, y, slideX + rowWidth, y + rowHeight, withAlpha(accent, (int) (220 * progress)));
                    graphics.drawString(client.font, module.name(), slideX + 7, y + 4, textColor, false);
                } else {
                    graphics.fill(slideX, y + 2, slideX + 2, y + 11, accentColor);
                    graphics.drawString(client.font, module.name(), slideX + 7, y + 2, textColor, false);
                }
                y += rowHeight + (style == 3 ? 1 : 3);
                if (y >= bottom) break;
            }
            graphics.pose().popMatrix();
        }
        if (ApexClient.isEnabled("Performance Monitor")) drawPerformanceMonitor(graphics, client);
    }

    private static void drawPerformanceMonitor(GuiGraphics graphics, Minecraft client) {
        double fps = PerformanceController.averageFps();
        Runtime runtime = Runtime.getRuntime();
        long used = runtime.totalMemory() - runtime.freeMemory();
        long max = Math.max(1L, runtime.maxMemory());
        int memoryPercent = (int) Math.round(used * 100.0 / max);
        String fpsText = PerformanceController.hasFrameSamples() ? String.format(Locale.ROOT, "%.0f", fps) : "--";
        String label = "APEX PERF  " + fpsText + " FPS  "
                + String.format(Locale.ROOT, "%.1f ms  HEAP %d%%", PerformanceController.averageFrameMillis(), memoryPercent);
        int width = client.font.width(label);
        int x = client.getWindow().getGuiScaledWidth() - width - 18;
        graphics.fill(x - 7, 7, x + width + 7, 25, 0xC90A101B);
        graphics.fill(x - 7, 7, x - 5, 25, ModuleRegistry.hudAccentColor | 0xFF000000);
        graphics.drawString(client.font, label, x, 13, 0xFFF0F5FA, false);
    }

    private static int withAlpha(int color, int alpha) {
        return (Math.max(0, Math.min(255, alpha)) << 24) | (color & 0x00FFFFFF);
    }
    private static void border(GuiGraphics graphics, int x1, int y1, int x2, int y2, int color) {
        graphics.fill(x1, y1, x2, y1 + 1, color);
        graphics.fill(x1, y2 - 1, x2, y2, color);
        graphics.fill(x1, y1, x1 + 1, y2, color);
        graphics.fill(x2 - 1, y1, x2, y2, color);
    }
}
