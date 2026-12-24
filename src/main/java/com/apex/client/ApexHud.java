package com.apex.client;

import com.apex.client.gui.ApexClientScreen;
import com.apex.client.module.Module;
import com.apex.client.module.ModuleRegistry;
import com.apex.client.performance.PerformanceController;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.Identifier;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public final class ApexHud {
    private static final Map<String, Float> MODULE_PROGRESS = new HashMap<>(8);
    private static int activeHudLeft = -1;
    private static int activeHudTop = -1;
    private static int activeHudRight = -1;
    private static int activeHudBottom = -1;
    private static long lastWidgetUpdateNanos;
    private static long lastStaticModuleSyncNanos;
    private static String fpsWidgetText = "--";
    private static String coordinatesWidgetText = "--";
    private static String directionWidgetText = "--";
    private static String pingWidgetText = "--";

    private ApexHud() {}

    public static void register() {
        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("apex", "active_modules"), ApexHud::render);
    }

    private static void render(GuiGraphics graphics, net.minecraft.client.DeltaTracker tickCounter) {
        Minecraft client = Minecraft.getInstance();
        activeHudLeft = activeHudTop = activeHudRight = activeHudBottom = -1;

        // The Minecraft debug overlay is intentionally a zero-Apex-work path.
        // This prevents the Apex HUD, animations, and telemetry sampling from
        // adding any per-frame work while F3 is open.
        if (client.getDebugOverlay().showDebugScreen()) {
            PerformanceController.resetFrameBaseline();
            return;
        }

        PerformanceController.recordFrame();
        // Avoid painting the in-game HUD over the Apex configuration window itself.
        if (client.options.hideGui || client.player == null || client.screen instanceof ApexClientScreen) return;

        List<Module> moduleOrder = ModuleRegistry.hudModuleSortAlphabetically
                ? ModuleRegistry.alphabetical() : ModuleRegistry.all();

        if (ModuleRegistry.hudVisible) {
            long now = System.nanoTime();
            if (!ModuleRegistry.hudModuleListVisible) {
                if (!MODULE_PROGRESS.isEmpty()) MODULE_PROGRESS.clear();
            } else if (!ModuleRegistry.hudAnimations
                    && (lastStaticModuleSyncNanos == 0L
                    || now - lastStaticModuleSyncNanos >= 250_000_000L)) {
                MODULE_PROGRESS.clear();
                for (Module module : moduleOrder) {
                    if (module.enabled()) MODULE_PROGRESS.put(module.name(), 1.0f);
                }
                lastStaticModuleSyncNanos = now;
            } else if (ModuleRegistry.hudAnimations
                    && PerformanceController.shouldUpdateHudAnimations(now)) {
                for (Module module : moduleOrder) {
                    float old = MODULE_PROGRESS.getOrDefault(module.name(), 0.0f);
                    float target = module.enabled() ? 1.0f : 0.0f;
                    float next = old < target ? Math.min(target, old + 0.25f) : Math.max(target, old - 0.25f);
                    if (next > 0.008f) MODULE_PROGRESS.put(module.name(), next);
                    else MODULE_PROGRESS.remove(module.name());
                }
            }

            int style = Math.max(0, Math.min(3, ModuleRegistry.hudStyle));
            int headerWidth = style == 3 ? 108 : 146;
            int headerHeight = style == 3 ? 18 : 23;
            int screenWidth = client.getWindow().getGuiScaledWidth();
            int screenHeight = client.getWindow().getGuiScaledHeight();
            float configuredScale = Math.max(0.60f, Math.min(1.50f, ModuleRegistry.hudScale));
            // Preserve the saved HUD scale, but temporarily fit it to unusually small viewports.
            float maxHorizontalScale = Math.max(0.10f, (screenWidth - 8.0f) / 190.0f);
            float maxHeaderScale = Math.max(0.10f, (screenHeight - 12.0f) / (headerHeight + 5.0f));
            float scale = Math.max(0.10f, Math.min(configuredScale,
                    Math.min(maxHorizontalScale, maxHeaderScale)));
            int safeHudX = clamp(ModuleRegistry.hudX, 4,
                    Math.max(4, screenWidth - (int) Math.ceil(190.0 * scale) - 4));
            int safeHudY = clamp(ModuleRegistry.hudY, 4,
                    Math.max(4, screenHeight - (int) Math.ceil((headerHeight + 5.0) * scale) - 4));
            graphics.pose().pushMatrix();
            graphics.pose().translate((float) safeHudX, (float) safeHudY);
            graphics.pose().scale(scale, scale);
            int accent = ModuleRegistry.hudAccentColor | 0xFF000000;
            int x = 0, y = 0;
            float pulse = 0.78f + 0.22f * (float) (0.5 + 0.5 * Math.sin(now / 360_000_000.0));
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
            int maxHudWidth = headerWidth;
            if (ModuleRegistry.hudModuleListVisible) {
                int displayedModules = 0;
                int maxEntries = clamp(ModuleRegistry.hudModuleMaxEntries, 1, 10);
                for (Module module : moduleOrder) {
                    float progress = MODULE_PROGRESS.getOrDefault(module.name(), 0.0f);
                    if (progress <= 0.008f) continue;
                    if (displayedModules >= maxEntries) break;

                    int labelWidth = client.font.width(module.name());
                    int rowWidth = Math.min(190, labelWidth + (style == 3 ? 10 : 20));
                    int rowHeight = ModuleRegistry.hudModuleCompact ? 12 : (style == 3 ? 13 : 17);
                    if (safeHudY + (int) Math.ceil((y + rowHeight) * scale) > screenHeight - 4) break;

                    int slideX = Math.max(2, x - (int) ((1.0f - progress) * 24.0f));
                    maxHudWidth = Math.max(maxHudWidth, rowWidth);
                    int rowAlpha = Math.max(0, Math.min(220, (int) (205 * progress)));
                    int textColor = withAlpha(0xFFF3F6FB, (int) (255 * progress));
                    int accentColor = withAlpha(accent, (int) (255 * progress));
                    int textY = y + Math.max(1, (rowHeight - 9) / 2);
                    boolean shadow = ModuleRegistry.hudModuleTextShadow;

                    if (style == 0) {
                        if (ModuleRegistry.hudModuleBackground) {
                            graphics.fill(slideX, y, slideX + rowWidth, y + rowHeight, withAlpha(0xB90A101B, rowAlpha));
                        }
                        graphics.fill(slideX, y, slideX + 2, y + rowHeight, accentColor);
                        graphics.drawString(client.font, module.name(), slideX + 8, textY, textColor, shadow);
                    } else if (style == 1) {
                        graphics.fill(slideX, y + 2, slideX + 3, y + rowHeight - 2, accentColor);
                        graphics.drawString(client.font, module.name(), slideX + 8, textY, textColor, shadow);
                    } else if (style == 2) {
                        if (ModuleRegistry.hudModuleBackground) {
                            graphics.fill(slideX - 1, y - 1, slideX + rowWidth + 1, y + rowHeight + 1,
                                    withAlpha(accent, (int) (45 * progress)));
                            graphics.fill(slideX, y, slideX + rowWidth, y + rowHeight, withAlpha(0xE009101B, rowAlpha));
                            border(graphics, slideX, y, slideX + rowWidth, y + rowHeight,
                                    withAlpha(accent, (int) (220 * progress)));
                        }
                        graphics.drawString(client.font, module.name(), slideX + 7, textY, textColor, shadow);
                    } else {
                        if (ModuleRegistry.hudModuleBackground) {
                            graphics.fill(slideX, y, slideX + rowWidth, y + rowHeight, withAlpha(0xAA0A101B, rowAlpha));
                        }
                        graphics.fill(slideX, y + 2, slideX + 2, y + rowHeight - 2, accentColor);
                        graphics.drawString(client.font, module.name(), slideX + 7, textY, textColor, shadow);
                    }
                    y += rowHeight + (ModuleRegistry.hudModuleCompact ? 1 : (style == 3 ? 1 : 3));
                    displayedModules++;
                }
            }
            graphics.pose().popMatrix();
            activeHudLeft = Math.max(0, safeHudX - 24);
            activeHudTop = safeHudY;
            activeHudRight = Math.min(screenWidth, safeHudX + (int) Math.ceil((maxHudWidth + 2) * scale));
            activeHudBottom = Math.min(screenHeight, safeHudY + (int) Math.ceil((y + 2) * scale));
        }
        drawHudWidgets(graphics, client);
        if (ApexClient.isEnabled("Performance Monitor")) drawPerformanceMonitor(graphics, client);
    }

    /**
     * Lightweight local-only widgets. Text values refresh four times per second;
     * key states are sampled per rendered frame so the keystroke display remains responsive.
     */
    private static void drawHudWidgets(GuiGraphics graphics, Minecraft client) {
        boolean showFps = ApexClient.isEnabled("FPS Display");
        boolean showCoordinates = ApexClient.isEnabled("Coordinates");
        boolean showDirection = ApexClient.isEnabled("Direction");
        boolean showPing = ApexClient.isEnabled("Ping Display");
        boolean showKeys = ApexClient.isEnabled("Keystrokes");
        if (!showFps && !showCoordinates && !showDirection && !showPing && !showKeys) return;

        long now = System.nanoTime();
        if (lastWidgetUpdateNanos == 0L || now - lastWidgetUpdateNanos >= 250_000_000L) {
            if (showFps) fpsWidgetText = client.getFps() + " FPS";
            if (showCoordinates) {
                var pos = client.player.blockPosition();
                coordinatesWidgetText = String.format(Locale.ROOT, "%d, %d, %d",
                        pos.getX(), pos.getY(), pos.getZ());
            }
            if (showDirection) {
                directionWidgetText = client.player.getDirection().getName().toUpperCase(Locale.ROOT);
            }
            if (showPing) {
                var connection = client.getConnection();
                var info = connection == null ? null : connection.getPlayerInfo(client.player.getUUID());
                pingWidgetText = info == null ? "--" : info.getLatency() + " ms";
            }
            lastWidgetUpdateNanos = now;
        }

        int screenWidth = client.getWindow().getGuiScaledWidth();
        int screenHeight = client.getWindow().getGuiScaledHeight();
        int lineCount = (showFps ? 1 : 0) + (showCoordinates ? 1 : 0)
                + (showDirection ? 1 : 0) + (showPing ? 1 : 0);
        int width = 96;
        if (showFps) width = Math.max(width, client.font.width("FPS") + client.font.width(fpsWidgetText) + 24);
        if (showCoordinates) width = Math.max(width, client.font.width("XYZ") + client.font.width(coordinatesWidgetText) + 24);
        if (showDirection) width = Math.max(width, client.font.width("FACING") + client.font.width(directionWidgetText) + 24);
        if (showPing) width = Math.max(width, client.font.width("PING") + client.font.width(pingWidgetText) + 24);
        if (showKeys) width = Math.max(width, 5 * 18 + 4 * 3 + 12);
        if (screenWidth < 96) return;
        width = Math.min(width, screenWidth - 16);
        int height = 8 + lineCount * 16 + (showKeys ? 40 : 0);
        if (height > screenHeight - 16) return;

        int x = Math.max(8, screenWidth - width - 8);
        int y = 8;
        if (intersects(x, y, x + width, y + height,
                activeHudLeft, activeHudTop, activeHudRight, activeHudBottom)) {
            y = Math.max(8, screenHeight - height - 8);
        }
        if (intersects(x, y, x + width, y + height,
                activeHudLeft, activeHudTop, activeHudRight, activeHudBottom)) {
            x = 8;
            y = 8;
            if (intersects(x, y, x + width, y + height,
                    activeHudLeft, activeHudTop, activeHudRight, activeHudBottom)) {
                y = Math.max(8, screenHeight - height - 8);
                if (intersects(x, y, x + width, y + height,
                        activeHudLeft, activeHudTop, activeHudRight, activeHudBottom)) return;
            }
        }

        int accent = ModuleRegistry.hudAccentColor | 0xFF000000;
        graphics.fill(x, y, x + width, y + height, 0xC30A101B);
        graphics.fill(x, y, x + 2, y + height, accent);
        int rowY = y + 4;
        if (showFps) {
            drawWidgetLine(graphics, client, x, rowY, width, "FPS", fpsWidgetText);
            rowY += 16;
        }
        if (showCoordinates) {
            drawWidgetLine(graphics, client, x, rowY, width, "XYZ", coordinatesWidgetText);
            rowY += 16;
        }
        if (showDirection) {
            drawWidgetLine(graphics, client, x, rowY, width, "FACING", directionWidgetText);
            rowY += 16;
        }
        if (showPing) {
            drawWidgetLine(graphics, client, x, rowY, width, "PING", pingWidgetText);
            rowY += 16;
        }
        if (showKeys) drawKeystrokes(graphics, client, x + 6, rowY + 1);

        if (activeHudLeft < 0) {
            activeHudLeft = x;
            activeHudTop = y;
            activeHudRight = Math.min(screenWidth, x + width);
            activeHudBottom = Math.min(screenHeight, y + height);
        } else {
            activeHudLeft = Math.min(activeHudLeft, x);
            activeHudTop = Math.min(activeHudTop, y);
            activeHudRight = Math.max(activeHudRight, Math.min(screenWidth, x + width));
            activeHudBottom = Math.max(activeHudBottom, Math.min(screenHeight, y + height));
        }
    }

    private static void drawWidgetLine(GuiGraphics graphics, Minecraft client,
                                       int x, int y, int width, String label, String value) {
        graphics.drawString(client.font, label, x + 8, y, 0xFF9EB0C4, false);
        String safeValue = fontSafe(client, value, Math.max(1, width - client.font.width(label) - 24));
        graphics.drawString(client.font, safeValue,
                x + width - client.font.width(safeValue) - 8, y, 0xFFF3F6FB, true);
    }

    private static void drawKeystrokes(GuiGraphics graphics, Minecraft client, int x, int y) {
        var options = client.options;
        drawKey(graphics, client, x + 21, y, 18, "W", options.keyUp.isDown());
        drawKey(graphics, client, x, y + 19, 18, "A", options.keyLeft.isDown());
        drawKey(graphics, client, x + 21, y + 19, 18, "S", options.keyDown.isDown());
        drawKey(graphics, client, x + 42, y + 19, 18, "D", options.keyRight.isDown());
        drawKey(graphics, client, x + 63, y + 19, 34, "SPACE", options.keyJump.isDown());
    }

    private static void drawKey(GuiGraphics graphics, Minecraft client,
                                int x, int y, int width, String label, boolean pressed) {
        int fill = pressed ? ModuleRegistry.hudAccentColor | 0xFF000000 : 0xAA263241;
        graphics.fill(x, y, x + width, y + 16, fill);
        graphics.fill(x, y, x + width, y + 1, pressed ? 0xFFFFFFFF : 0x665D6C7D);
        int textWidth = client.font.width(label);
        graphics.drawString(client.font, label,
                x + (width - textWidth) / 2, y + 4,
                pressed ? 0xFFFFFFFF : 0xFFB8C4D2, true);
    }

    private static long lastMonitorTextUpdate;
    private static String monitorLineOne = "APEX PERF  -- FPS  ·  1% LOW --";
    private static String monitorLineTwo = "FRAME -- ms  ·  WORST -- ms  ·  HEAP --%  ·  STUTTERS --/min";

    private static void drawPerformanceMonitor(GuiGraphics graphics, Minecraft client) {
        long now = System.nanoTime();
        if (lastMonitorTextUpdate == 0L || now - lastMonitorTextUpdate >= 500_000_000L) {
            double fps = PerformanceController.averageFps();
            double low = PerformanceController.onePercentLowFps();
            double frame = PerformanceController.averageFrameMillis();
            double worst = PerformanceController.worstFrameMillis();
            Runtime runtime = Runtime.getRuntime();
            long used = runtime.totalMemory() - runtime.freeMemory();
            long max = Math.max(1L, runtime.maxMemory());
            int heapPercent = (int) Math.round(used * 100.0 / max);
            String fpsText = PerformanceController.hasFrameSamples()
                    ? String.format(Locale.ROOT, "%.0f", fps) : "--";
            String lowText = PerformanceController.hasFrameSamples()
                    ? String.format(Locale.ROOT, "%.0f", low) : "--";
            monitorLineOne = "APEX PERF  " + fpsText + " FPS  ·  1% LOW " + lowText;
            monitorLineTwo = "FRAME " + String.format(Locale.ROOT, "%.1f ms", frame)
                    + "  ·  WORST " + String.format(Locale.ROOT, "%.0f ms", worst)
                    + "  ·  HEAP " + heapPercent + "%"
                    + "  ·  STUTTERS " + PerformanceController.stuttersLastMinute() + "/min";
            lastMonitorTextUpdate = now;
        }

        int screenWidth = client.getWindow().getGuiScaledWidth();
        int screenHeight = client.getWindow().getGuiScaledHeight();
        int maxTextWidth = Math.max(24, screenWidth - 40);
        String lineOne = fontSafe(client, monitorLineOne, maxTextWidth);
        String lineTwo = fontSafe(client, monitorLineTwo, maxTextWidth);
        int textWidth = Math.min(maxTextWidth,
                Math.max(client.font.width(lineOne), client.font.width(lineTwo)));
        int boxWidth = textWidth + 16;
        int boxHeight = 35;

        int rightX = Math.max(8, screenWidth - boxWidth - 8);
        int leftX = 8;
        int topY = 7;
        int bottomY = Math.max(7, screenHeight - boxHeight - 7);
        int x = rightX;
        int y = topY;
        if (intersects(x - 7, y, x + boxWidth + 7, y + boxHeight,
                activeHudLeft, activeHudTop, activeHudRight, activeHudBottom)) {
            x = leftX;
            if (intersects(x - 7, y, x + boxWidth + 7, y + boxHeight,
                    activeHudLeft, activeHudTop, activeHudRight, activeHudBottom)) {
                x = rightX;
                y = bottomY;
                if (intersects(x - 7, y, x + boxWidth + 7, y + boxHeight,
                        activeHudLeft, activeHudTop, activeHudRight, activeHudBottom)) {
                    x = leftX;
                    if (intersects(x - 7, y, x + boxWidth + 7, y + boxHeight,
                            activeHudLeft, activeHudTop, activeHudRight, activeHudBottom)) return;
                }
            }
        }

        graphics.fill(x - 7, y, x + boxWidth + 7, y + boxHeight, 0xC90A101B);
        graphics.fill(x - 7, y, x - 5, y + boxHeight, ModuleRegistry.hudAccentColor | 0xFF000000);
        graphics.drawString(client.font, lineOne, x, y + 5, 0xFFF0F5FA, false);
        graphics.drawString(client.font, lineTwo, x, y + 19, 0xFFB8C7D8, false);
    }

    private static boolean intersects(int left, int top, int right, int bottom,
                                      int otherLeft, int otherTop, int otherRight, int otherBottom) {
        return otherLeft >= 0 && otherTop >= 0
                && left < otherRight && right > otherLeft
                && top < otherBottom && bottom > otherTop;
    }

    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }

    private static String fontSafe(Minecraft client, String value, int maxWidth) {
        if (client.font.width(value) <= maxWidth) return value;
        String clipped = client.font.plainSubstrByWidth(value, Math.max(1, maxWidth - client.font.width("…")));
        return clipped + "…";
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
