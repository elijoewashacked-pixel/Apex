package com.apex.client;

import com.apex.client.module.Module;
import com.apex.client.module.ModuleRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.resources.Identifier;

import java.util.Locale;

/**
 * Low-allocation HUD overlay.
 *
 * The module list and text metrics are cached; dynamic text is rebuilt at 10 Hz
 * rather than allocating lists, formatted strings, and registry snapshots every frame.
 */
public final class ApexHud {
    private static final Module[] MODULES = ModuleRegistry.all().toArray(Module[]::new);
    private static final float[] MODULE_PROGRESS = new float[MODULES.length];
    private static final boolean[] MODULE_ENABLED = new boolean[MODULES.length];
    private static final String[] INFO_LINES = new String[4];

    private static long lastFrameNanos;
    private static long nextSnapshotNanos;
    private static int infoLineCount;
    private static int infoWidth;
    private static int cachedFps;
    private static int cachedPing = -1;
    private static String cachedCoordinates = "";
    private static String cachedDirection = "";

    private ApexHud() {}

    public static void register() {
        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("apex", "active_modules"), ApexHud::render);
    }

    private static void render(GuiGraphics graphics, net.minecraft.client.DeltaTracker tickCounter) {
        Minecraft client = Minecraft.getInstance();
        if (client.options.hideGui || client.player == null) return;

        boolean showModules = ModuleRegistry.hudShowActiveModules;
        boolean showKeys = ModuleRegistry.hudShowKeystrokes;
        boolean showInfo = ModuleRegistry.hudShowFps || ModuleRegistry.hudShowPing
                || ModuleRegistry.hudShowCoordinates || ModuleRegistry.hudShowDirection;
        if (!showModules && !showKeys && !showInfo) return;

        long now = System.nanoTime();
        float frameDelta = lastFrameNanos == 0L ? 0.016f
                : Math.max(0.0f, Math.min(0.05f, (now - lastFrameNanos) / 1_000_000_000.0f));
        lastFrameNanos = now;

        if (now >= nextSnapshotNanos) {
            refreshSnapshot(client);
            nextSnapshotNanos = now + 100_000_000L;
        }

        int style = Math.max(0, Math.min(3, ModuleRegistry.hudStyle));
        int accent = ModuleRegistry.hudAccentColor | 0xFF000000;
        if (showModules) {
            updateModuleProgress(frameDelta);
            renderModules(graphics, client, style, accent, now);
        }
        if (infoLineCount > 0 || showKeys) {
            renderPlayerInfo(graphics, client, style, accent, showKeys);
        }
    }

    private static void refreshSnapshot(Minecraft client) {
        for (int i = 0; i < MODULES.length; i++) {
            MODULE_ENABLED[i] = MODULES[i].enabled();
        }
        cachedFps = client.getFps();
        PlayerInfo info = client.getConnection() == null ? null
                : client.getConnection().getPlayerInfo(client.player.getUUID());
        cachedPing = info == null ? -1 : info.getLatency();
        cachedCoordinates = formatCoordinate(client.player.getX()) + "  "
                + formatCoordinate(client.player.getY()) + "  "
                + formatCoordinate(client.player.getZ());
        cachedDirection = client.player.getDirection().getName().toUpperCase(Locale.ROOT);

        infoLineCount = 0;
        infoWidth = 0;
        if (ModuleRegistry.hudShowFps) addInfoLine("FPS  " + cachedFps, client);
        if (ModuleRegistry.hudShowPing) addInfoLine("PING  " + (cachedPing < 0 ? "--" : cachedPing + " ms"), client);
        if (ModuleRegistry.hudShowCoordinates) addInfoLine("XYZ  " + cachedCoordinates, client);
        if (ModuleRegistry.hudShowDirection) addInfoLine("FACING  " + cachedDirection, client);
    }

    private static void addInfoLine(String line, Minecraft client) {
        if (infoLineCount >= INFO_LINES.length) return;
        INFO_LINES[infoLineCount++] = line;
        infoWidth = Math.max(infoWidth, client.font.width(line));
    }

    private static String formatCoordinate(double value) {
        long tenths = Math.round(value * 10.0);
        boolean negative = tenths < 0;
        long absolute = Math.abs(tenths);
        long whole = absolute / 10;
        long fraction = absolute % 10;
        return (negative ? "-" : "") + whole + "." + fraction;
    }

    private static void updateModuleProgress(float frameDelta) {
        float step = frameDelta * 7.5f;
        for (int i = 0; i < MODULES.length; i++) {
            float old = MODULE_PROGRESS[i];
            float target = MODULE_ENABLED[i] ? 1.0f : 0.0f;
            float next;
            if (!ModuleRegistry.hudAnimations) {
                next = target;
            } else {
                next = old < target ? Math.min(target, old + step) : Math.max(target, old - step);
            }
            MODULE_PROGRESS[i] = next > 0.008f ? next : 0.0f;
        }
    }

    private static void renderModules(GuiGraphics graphics, Minecraft client, int style, int accent, long now) {
        int x = Math.max(0, Math.min(client.getWindow().getGuiScaledWidth() - 40, ModuleRegistry.hudX));
        int y = Math.max(0, Math.min(client.getWindow().getGuiScaledHeight() - 40, ModuleRegistry.hudY));
        float pulse = 0.78f + 0.22f * (float) (0.5 + 0.5 * Math.sin(now / 360_000_000.0));
        int headerWidth = style == 3 ? 108 : 146;
        int headerHeight = style == 3 ? 18 : 23;

        if (style == 1) {
            graphics.drawString(client.font, "APEX", x + 2, y + 2, accent, false);
            graphics.drawString(client.font, "ACTIVE MODULES", x + 45, y + 2, 0xFFD4DCE7, false);
        } else if (style == 2) {
            graphics.fill(x - 2, y - 2, x + headerWidth + 2, y + headerHeight + 2,
                    withAlpha(accent, (int) (46 * pulse)));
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
        int screenBottom = client.getWindow().getGuiScaledHeight() - 18;
        for (int i = 0; i < MODULES.length; i++) {
            float progress = MODULE_PROGRESS[i];
            if (progress <= 0.008f) continue;
            String name = MODULES[i].name();
            int labelWidth = client.font.width(name);
            int rowWidth = Math.min(190, labelWidth + (style == 3 ? 10 : 20));
            int rowHeight = style == 3 ? 13 : 17;
            int slideX = x - (int) ((1.0f - progress) * 24.0f);
            int rowAlpha = Math.max(0, Math.min(220, (int) (205 * progress)));
            int textColor = withAlpha(0xFFF3F6FB, (int) (255 * progress));
            int accentColor = withAlpha(accent, (int) (255 * progress));

            if (style == 0) {
                graphics.fill(slideX, y, slideX + rowWidth, y + rowHeight, withAlpha(0xB90A101B, rowAlpha));
                graphics.fill(slideX, y, slideX + 2, y + rowHeight, accentColor);
                graphics.drawString(client.font, name, slideX + 8, y + 4, textColor, false);
            } else if (style == 1) {
                graphics.fill(slideX, y + 3, slideX + 3, y + 12, accentColor);
                graphics.drawString(client.font, name, slideX + 8, y + 3, textColor, false);
            } else if (style == 2) {
                graphics.fill(slideX - 1, y - 1, slideX + rowWidth + 1, y + rowHeight + 1,
                        withAlpha(accent, (int) (45 * progress)));
                graphics.fill(slideX, y, slideX + rowWidth, y + rowHeight, withAlpha(0xE009101B, rowAlpha));
                border(graphics, slideX, y, slideX + rowWidth, y + rowHeight,
                        withAlpha(accent, (int) (220 * progress)));
                graphics.drawString(client.font, name, slideX + 7, y + 4, textColor, false);
            } else {
                graphics.fill(slideX, y + 2, slideX + 2, y + 11, accentColor);
                graphics.drawString(client.font, name, slideX + 7, y + 2, textColor, false);
            }

            y += rowHeight + (style == 3 ? 1 : 3);
            if (y >= screenBottom) break;
        }
    }

    private static void renderPlayerInfo(GuiGraphics graphics, Minecraft client, int style,
                                         int accent, boolean showKeys) {
        int x = Math.max(0, ModuleRegistry.hudInfoX);
        int y = Math.max(0, ModuleRegistry.hudInfoY);
        int width = Math.max(infoWidth, showKeys ? 72 : 0) + 16;
        int height = (infoLineCount == 0 ? 0 : 17 + infoLineCount * 12)
                + (showKeys ? 48 : 0);
        int screenW = client.getWindow().getGuiScaledWidth();
        int screenH = client.getWindow().getGuiScaledHeight();
        x = Math.min(x, Math.max(0, screenW - width));
        y = Math.min(y, Math.max(0, screenH - height));

        int panelHeight = infoLineCount == 0 ? 0 : 17 + infoLineCount * 12;
        if (panelHeight > 0) {
            graphics.fill(x, y, x + width, y + panelHeight, style == 2 ? 0xE009101B : 0xB90A101B);
            graphics.fill(x, y, x + 2, y + panelHeight, accent);
            if (style == 2) border(graphics, x, y, x + width, y + panelHeight, withAlpha(accent, 220));
            graphics.drawString(client.font, "APEX  /  STATUS", x + 8, y + 5, accent, false);
            int lineY = y + 18;
            for (int i = 0; i < infoLineCount; i++) {
                graphics.drawString(client.font, INFO_LINES[i], x + 8, lineY, 0xFFE3EAF3, false);
                lineY += 12;
            }
        }
        if (showKeys) {
            int keysY = y + panelHeight + 3;
            renderKeystrokes(graphics, client, x + 4, keysY, accent);
        }
    }

    private static void renderKeystrokes(GuiGraphics graphics, Minecraft client, int x, int y, int accent) {
        drawKey(graphics, client, "W", x + 25, y, client.options.keyUp.isDown(), accent);
        drawKey(graphics, client, "A", x + 3, y + 20, client.options.keyLeft.isDown(), accent);
        drawKey(graphics, client, "S", x + 25, y + 20, client.options.keyDown.isDown(), accent);
        drawKey(graphics, client, "D", x + 47, y + 20, client.options.keyRight.isDown(), accent);
    }

    private static void drawKey(GuiGraphics graphics, Minecraft client, String label,
                                int x, int y, boolean active, int accent) {
        graphics.fill(x, y, x + 20, y + 18, active ? withAlpha(accent, 190) : 0xB90A101B);
        border(graphics, x, y, x + 20, y + 18, active ? 0xFFFFFFFF : 0xFF657387);
        graphics.drawString(client.font, label, x + 7, y + 5, active ? 0xFF08111A : 0xFFF0F5FA, false);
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
