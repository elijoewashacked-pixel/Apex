package com.apex.client;

import com.apex.client.config.ClientConfig;
import com.apex.client.module.Module;
import com.apex.client.module.ModuleRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.resources.Identifier;
import org.lwjgl.glfw.GLFW;

/**
 * Configurable, low-allocation HUD.
 * Dynamic text and player/module state refresh at 10 Hz; drawing uses cached data.
 */
public final class ApexHud {
    private static final Module[] MODULES = ModuleRegistry.all().toArray(Module[]::new);
    private static final String[] MODULE_NAMES = new String[MODULES.length];
    private static final int[] MODULE_WIDTHS = new int[MODULES.length];
    private static final float[] MODULE_PROGRESS = new float[MODULES.length];
    private static final boolean[] MODULE_ENABLED = new boolean[MODULES.length];
    private static final String[] INFO_LINES = new String[4];

    private static long lastFrameNanos;
    private static long nextSnapshotNanos;
    private static int infoLineCount;
    private static int infoWidth;
    private static boolean moduleWidthsReady;

    private static int moduleBoundsX, moduleBoundsY, moduleBoundsW, moduleBoundsH;
    private static int infoBoundsX, infoBoundsY, infoBoundsW, infoBoundsH;
    private static boolean hudEditMode;
    private static int dragTarget;
    private static double dragOffsetX, dragOffsetY;

    private ApexHud() {
        for (int i = 0; i < MODULES.length; i++) MODULE_NAMES[i] = MODULES[i].name();
    }

    public static void register() {
        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("apex", "active_modules"), ApexHud::render);
    }

    public static boolean isEditing() {
        return hudEditMode;
    }

    /** F8 enters edit mode and releases the cursor; F8 again exits it. */
    public static void toggleEditMode(Minecraft client) {
        if (client.screen != null) return;
        if (hudEditMode) {
            hudEditMode = false;
            dragTarget = 0;
            ClientConfig.save();
            client.mouseHandler.grabMouse();
        } else {
            hudEditMode = true;
            dragTarget = 0;
            client.mouseHandler.releaseMouse();
        }
    }

    /** Stop the editor without grabbing the mouse, used when another screen opens. */
    public static void stopEditMode() {
        hudEditMode = false;
        dragTarget = 0;
    }

    /**
     * Called by MouseHandlerMixin. Consumes only clicks used by the HUD editor,
     * leaving ordinary gameplay clicks untouched.
     */
    public static boolean handleMouseButton(int button, int action, double mouseX, double mouseY) {
        if (button != GLFW.GLFW_MOUSE_BUTTON_LEFT) return false;
        Minecraft client = Minecraft.getInstance();
        if (client.screen != null) return false;

        int buttonX = client.getWindow().getGuiScaledWidth() - 30;
        int buttonY = client.getWindow().getGuiScaledHeight() - 30;

        if (action == GLFW.GLFW_PRESS && inside(mouseX, mouseY, buttonX, buttonY, 22, 22)) {
            if (hudEditMode) {
                hudEditMode = false;
                dragTarget = 0;
                ClientConfig.save();
                client.mouseHandler.grabMouse();
            } else {
                // Also supports the pencil button when the game cursor has already been released.
                toggleEditMode(client);
            }
            return true;
        }

        if (!hudEditMode) return false;
        if (action == GLFW.GLFW_PRESS) {
            if (inside(mouseX, mouseY, moduleBoundsX, moduleBoundsY, moduleBoundsW, moduleBoundsH)) {
                dragTarget = 1;
                dragOffsetX = mouseX - ModuleRegistry.hudX;
                dragOffsetY = mouseY - ModuleRegistry.hudY;
            } else if (inside(mouseX, mouseY, infoBoundsX, infoBoundsY, infoBoundsW, infoBoundsH)) {
                dragTarget = 2;
                dragOffsetX = mouseX - ModuleRegistry.hudInfoX;
                dragOffsetY = mouseY - ModuleRegistry.hudInfoY;
            }
            // Consume every left click in edit mode so it cannot mine or attack.
            return true;
        } else if (action == GLFW.GLFW_RELEASE) {
            if (dragTarget != 0) {
                dragTarget = 0;
                ClientConfig.save();
            }
            return true;
        }
        return hudEditMode;
    }

    /** Called after MouseHandler updates its cursor coordinates. */
    public static void handleMouseMove(double mouseX, double mouseY) {
        if (!hudEditMode || dragTarget == 0) return;
        Minecraft client = Minecraft.getInstance();
        int screenW = client.getWindow().getGuiScaledWidth();
        int screenH = client.getWindow().getGuiScaledHeight();
        if (dragTarget == 1) {
            ModuleRegistry.hudX = clamp((int) Math.round(mouseX - dragOffsetX), 0, Math.max(0, screenW - Math.max(40, moduleBoundsW)));
            ModuleRegistry.hudY = clamp((int) Math.round(mouseY - dragOffsetY), 0, Math.max(0, screenH - Math.max(30, moduleBoundsH)));
        } else if (dragTarget == 2) {
            ModuleRegistry.hudInfoX = clamp((int) Math.round(mouseX - dragOffsetX), 0, Math.max(0, screenW - Math.max(40, infoBoundsW)));
            ModuleRegistry.hudInfoY = clamp((int) Math.round(mouseY - dragOffsetY), 0, Math.max(0, screenH - Math.max(30, infoBoundsH)));
        }
    }

    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }

    private static boolean inside(double mouseX, double mouseY, int x, int y, int w, int h) {
        return w > 0 && h > 0 && mouseX >= x && mouseY >= y && mouseX < x + w && mouseY < y + h;
    }

    private static void render(GuiGraphics graphics, net.minecraft.client.DeltaTracker tickCounter) {
        Minecraft client = Minecraft.getInstance();
        if (client.options.hideGui || client.player == null) return;

        long now = System.nanoTime();
        float frameDelta = lastFrameNanos == 0L ? 0.016f
                : Math.max(0.0f, Math.min(0.05f, (now - lastFrameNanos) / 1_000_000_000.0f));
        lastFrameNanos = now;

        if (now >= nextSnapshotNanos) {
            refreshSnapshot(client);
            nextSnapshotNanos = now + 100_000_000L;
        }

        int style = clamp(ModuleRegistry.hudStyle, 0, 4);
        int accent = ModuleRegistry.hudAccentColor | 0xFF000000;
        if (ModuleRegistry.hudShowActiveModules) {
            updateModuleProgress(frameDelta, style);
            renderModules(graphics, client, style, accent, now);
        } else {
            moduleBoundsW = moduleBoundsH = 0;
        }
        if (infoLineCount > 0 || ModuleRegistry.hudShowKeystrokes) {
            renderPlayerInfo(graphics, client, style, accent, ModuleRegistry.hudShowKeystrokes);
        } else {
            infoBoundsW = infoBoundsH = 0;
        }

        if (hudEditMode) renderEditOverlay(graphics, client, accent);
        renderPencilButton(graphics, client, accent);
    }

    private static void refreshSnapshot(Minecraft client) {
        for (int i = 0; i < MODULES.length; i++) MODULE_ENABLED[i] = MODULES[i].enabled();
        if (!moduleWidthsReady) {
            for (int i = 0; i < MODULES.length; i++) MODULE_WIDTHS[i] = client.font.width(MODULE_NAMES[i]);
            moduleWidthsReady = true;
        }

        PlayerInfo info = client.getConnection() == null ? null
                : client.getConnection().getPlayerInfo(client.player.getUUID());
        int ping = info == null ? -1 : info.getLatency();
        String coordinates = formatCoordinate(client.player.getX()) + "  "
                + formatCoordinate(client.player.getY()) + "  "
                + formatCoordinate(client.player.getZ());
        String direction = client.player.getDirection().getName().toUpperCase(java.util.Locale.ROOT);

        infoLineCount = 0;
        infoWidth = 0;
        if (ModuleRegistry.hudShowFps) addInfoLine("FPS  " + client.getFps(), client);
        if (ModuleRegistry.hudShowPing) addInfoLine("PING  " + (ping < 0 ? "--" : ping + " ms"), client);
        if (ModuleRegistry.hudShowCoordinates) addInfoLine("XYZ  " + coordinates, client);
        if (ModuleRegistry.hudShowDirection) addInfoLine("FACING  " + direction, client);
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
        return (negative ? "-" : "") + (absolute / 10) + "." + (absolute % 10);
    }

    private static void updateModuleProgress(float frameDelta, int style) {
        float step = frameDelta * 7.5f;
        for (int i = 0; i < MODULES.length; i++) {
            float target = MODULE_ENABLED[i] ? 1.0f : 0.0f;
            if (style == 4 || !ModuleRegistry.hudAnimations) {
                MODULE_PROGRESS[i] = target;
            } else {
                float old = MODULE_PROGRESS[i];
                float next = old < target ? Math.min(target, old + step) : Math.max(target, old - step);
                MODULE_PROGRESS[i] = next > 0.008f ? next : 0.0f;
            }
        }
    }

    private static void renderModules(GuiGraphics graphics, Minecraft client, int style, int accent, long now) {
        int screenW = client.getWindow().getGuiScaledWidth();
        int screenH = client.getWindow().getGuiScaledHeight();
        int x = clamp(ModuleRegistry.hudX, 0, Math.max(0, screenW - 40));
        int y = clamp(ModuleRegistry.hudY, 0, Math.max(0, screenH - 30));
        int startY = y;
        int headerWidth = style == 3 ? 108 : 146;
        int headerHeight = style == 3 ? 18 : 23;

        // Ultra Lite draws text only: no panel rectangles, borders, shadows, or pulse animation.
        if (style == 4) {
            graphics.drawString(client.font, "APEX", x, y, accent, false);
            y += 12;
            int rows = 0;
            int width = client.font.width("APEX");
            for (int i = 0; i < MODULES.length; i++) {
                if (MODULE_PROGRESS[i] <= 0.008f) continue;
                graphics.drawString(client.font, MODULE_NAMES[i], x, y, 0xFFF3F6FB, false);
                width = Math.max(width, MODULE_WIDTHS[i]);
                y += 11;
                rows++;
                if (y >= screenH - 10) break;
            }
            moduleBoundsX = x;
            moduleBoundsY = startY;
            moduleBoundsW = width;
            moduleBoundsH = Math.max(12, 12 + rows * 11);
            return;
        }

        float pulse = style == 2
                ? 0.78f + 0.22f * (float) (0.5 + 0.5 * Math.sin(now / 360_000_000.0))
                : 1.0f;
        int maxWidth = headerWidth;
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
        int screenBottom = screenH - 18;
        int renderedRows = 0;
        for (int i = 0; i < MODULES.length; i++) {
            float progress = MODULE_PROGRESS[i];
            if (progress <= 0.008f) continue;
            String name = MODULE_NAMES[i];
            int labelWidth = MODULE_WIDTHS[i];
            int rowWidth = Math.min(190, labelWidth + (style == 3 ? 10 : 20));
            maxWidth = Math.max(maxWidth, rowWidth);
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
                graphics.drawString(client.font, name, slideX + 8, y + 3, textColor, false);
                graphics.fill(slideX, y + 3, slideX + 3, y + 12, accentColor);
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
            renderedRows++;
            if (y >= screenBottom) break;
        }
        moduleBoundsX = x;
        moduleBoundsY = startY;
        moduleBoundsW = maxWidth;
        moduleBoundsH = Math.max(headerHeight, y - startY);
    }

    private static void renderPlayerInfo(GuiGraphics graphics, Minecraft client, int style,
                                         int accent, boolean showKeys) {
        int screenW = client.getWindow().getGuiScaledWidth();
        int screenH = client.getWindow().getGuiScaledHeight();
        int x = clamp(ModuleRegistry.hudInfoX, 0, screenW - 1);
        int y = clamp(ModuleRegistry.hudInfoY, 0, screenH - 1);
        int width = Math.max(infoWidth, showKeys ? 72 : 0) + 16;
        int panelHeight = infoLineCount == 0 ? 0 : 17 + infoLineCount * 12;
        int height = panelHeight + (showKeys ? 48 : 0);
        x = Math.min(x, Math.max(0, screenW - width));
        y = Math.min(y, Math.max(0, screenH - height));

        if (style != 4 && panelHeight > 0) {
            graphics.fill(x, y, x + width, y + panelHeight, style == 2 ? 0xE009101B : 0xB90A101B);
            graphics.fill(x, y, x + 2, y + panelHeight, accent);
            if (style == 2) border(graphics, x, y, x + width, y + panelHeight, withAlpha(accent, 220));
        }
        if (panelHeight > 0) {
            if (style == 4) {
                int lineY = y;
                for (int i = 0; i < infoLineCount; i++) {
                    graphics.drawString(client.font, INFO_LINES[i], x, lineY, 0xFFE3EAF3, false);
                    lineY += 11;
                }
            } else {
                graphics.drawString(client.font, "APEX  /  STATUS", x + 8, y + 5, accent, false);
                int lineY = y + 18;
                for (int i = 0; i < infoLineCount; i++) {
                    graphics.drawString(client.font, INFO_LINES[i], x + 8, lineY, 0xFFE3EAF3, false);
                    lineY += 12;
                }
            }
        }
        if (showKeys) {
            int keysY = y + panelHeight + 3;
            renderKeystrokes(graphics, client, x + 4, keysY, accent, style == 4);
        }

        infoBoundsX = x;
        infoBoundsY = y;
        infoBoundsW = width;
        infoBoundsH = Math.max(1, height);
    }

    private static void renderKeystrokes(GuiGraphics graphics, Minecraft client, int x, int y,
                                         int accent, boolean textOnly) {
        if (textOnly) {
            graphics.drawString(client.font, "W", x + 25, y, client.options.keyUp.isDown() ? accent : 0xFFF0F5FA, false);
            graphics.drawString(client.font, "A", x + 3, y + 11, client.options.keyLeft.isDown() ? accent : 0xFFF0F5FA, false);
            graphics.drawString(client.font, "S", x + 25, y + 11, client.options.keyDown.isDown() ? accent : 0xFFF0F5FA, false);
            graphics.drawString(client.font, "D", x + 47, y + 11, client.options.keyRight.isDown() ? accent : 0xFFF0F5FA, false);
            return;
        }
        drawKey(graphics, client, "W", x + 25, y, client.options.keyUp.isDown(), accent);
        drawKey(graphics, client, "A", x + 3, y + 20, client.options.keyLeft.isDown(), accent);
        drawKey(graphics, client, "S", x + 25, y + 20, client.options.keyDown.isDown(), accent);
        drawKey(graphics, client, "D", x + 47, y + 20, client.options.keyRight.isDown(), accent);
    }

    private static void renderEditOverlay(GuiGraphics graphics, Minecraft client, int accent) {
        if (moduleBoundsW > 0 && moduleBoundsH > 0) {
            border(graphics, moduleBoundsX - 2, moduleBoundsY - 2,
                    moduleBoundsX + moduleBoundsW + 2, moduleBoundsY + moduleBoundsH + 2, accent);
            graphics.drawString(client.font, "MODULE HUD  ·  DRAG", moduleBoundsX, Math.max(2, moduleBoundsY - 12),
                    0xFFFFFFFF, true);
        }
        if (infoBoundsW > 0 && infoBoundsH > 0) {
            border(graphics, infoBoundsX - 2, infoBoundsY - 2,
                    infoBoundsX + infoBoundsW + 2, infoBoundsY + infoBoundsH + 2, accent);
            graphics.drawString(client.font, "STATUS HUD  ·  DRAG", infoBoundsX, Math.max(2, infoBoundsY - 12),
                    0xFFFFFFFF, true);
        }
        graphics.drawString(client.font, "HUD EDIT MODE  ·  Drag a panel, click the pencil to finish",
                8, 8, 0xFFFFFFFF, true);
    }

    /** Small pencil button anchored to the bottom-right corner of the game viewport. */
    private static void renderPencilButton(GuiGraphics graphics, Minecraft client, int accent) {
        int x = client.getWindow().getGuiScaledWidth() - 30;
        int y = client.getWindow().getGuiScaledHeight() - 30;
        int background = hudEditMode ? 0xFF285A66 : 0xD9101B2A;
        graphics.fill(x, y, x + 22, y + 22, background);
        border(graphics, x, y, x + 22, y + 22, hudEditMode ? 0xFFFFFFFF : withAlpha(accent, 220));

        int iconColor = 0xFFF4F7FF;
        for (int i = 0; i < 6; i++) {
            graphics.fill(x + 5 + i, y + 14 - i, x + 8 + i, y + 17 - i, iconColor);
        }
        graphics.fill(x + 4, y + 16, x + 7, y + 19, 0xFFFFD18A);
        if (!hudEditMode) graphics.drawString(client.font, "F8", x - 15, y + 7, 0xFFD9E4EF, false);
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
