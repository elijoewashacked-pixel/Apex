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

import java.util.Locale;

/**
 * Independent, low-allocation HUD widgets.
 * Dynamic values update at 10 Hz, while rendering reads cached strings and fixed module arrays.
 */
public final class ApexHud {
    public static final int WIDGET_MODULES = 0;
    public static final int WIDGET_FPS = 1;
    public static final int WIDGET_PING = 2;
    public static final int WIDGET_COORDS = 3;
    public static final int WIDGET_TPS = 4;
    public static final int WIDGET_DIRECTION = 5;
    public static final int WIDGET_KEYS = 6;
    public static final int WIDGET_ARMOR = 7;

    private static final String[] WIDGET_LABELS = {
            "MODULES", "FPS", "PING", "COORDINATES", "SERVER TPS", "DIRECTION", "KEYSTROKES", "ARMOR"
    };
    private static final Module[] MODULES = ModuleRegistry.all().toArray(Module[]::new);
    private static final String[] MODULE_NAMES = new String[MODULES.length];
    private static final int[] MODULE_WIDTHS = new int[MODULES.length];
    private static final float[] MODULE_PROGRESS = new float[MODULES.length];
    private static final boolean[] MODULE_ENABLED = new boolean[MODULES.length];

    private static final String[] WIDGET_TEXT = new String[ModuleRegistry.HUD_WIDGET_COUNT];
    private static final int[] WIDGET_TEXT_WIDTH = new int[ModuleRegistry.HUD_WIDGET_COUNT];
    private static final int[] BOUNDS_X = new int[ModuleRegistry.HUD_WIDGET_COUNT];
    private static final int[] BOUNDS_Y = new int[ModuleRegistry.HUD_WIDGET_COUNT];
    private static final int[] BOUNDS_W = new int[ModuleRegistry.HUD_WIDGET_COUNT];
    private static final int[] BOUNDS_H = new int[ModuleRegistry.HUD_WIDGET_COUNT];

    private static long lastFrameNanos;
    private static long nextSnapshotNanos;
    private static boolean moduleWidthsReady;

    private static boolean hudEditMode;
    private static int dragTarget = -1;
    private static double dragOffsetX;
    private static double dragOffsetY;

    private static long lastServerGameTime = Long.MIN_VALUE;
    private static long lastServerPacketNanos;
    private static double estimatedServerTps = -1.0;

    private ApexHud() {
        for (int i = 0; i < MODULES.length; i++) MODULE_NAMES[i] = MODULES[i].name();
    }

    public static void register() {
        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("apex", "active_modules"), ApexHud::render);
    }

    /**
     * Estimate TPS from successive server time packets, using game-time ticks divided
     * by elapsed wall-clock time. A missing estimate is shown as "--", never client FPS.
     */
    public static void recordServerTimeUpdate(long gameTime) {
        long now = System.nanoTime();
        if (lastServerGameTime == Long.MIN_VALUE) {
            lastServerGameTime = gameTime;
            lastServerPacketNanos = now;
            return;
        }
        long ticks = gameTime - lastServerGameTime;
        double elapsed = (now - lastServerPacketNanos) / 1_000_000_000.0;
        if (elapsed > 10.0 || ticks < 0) {
            lastServerGameTime = gameTime;
            lastServerPacketNanos = now;
            return;
        }
        // Keep accumulating game ticks until a stable half-second sample window exists.
        if (elapsed >= 0.5 && ticks > 0) {
            double sample = ticks / elapsed;
            if (Double.isFinite(sample) && sample >= 0.0 && sample <= 40.0) {
                double bounded = Math.min(20.0, sample);
                estimatedServerTps = estimatedServerTps < 0.0
                        ? bounded : estimatedServerTps * 0.65 + bounded * 0.35;
            }
            lastServerGameTime = gameTime;
            lastServerPacketNanos = now;
        }
    }

    public static boolean isEditing() {
        return hudEditMode;
    }

    /** F8 or the pencil button enters/leaves in-world layout mode. */
    public static void toggleEditMode(Minecraft client) {
        if (client.screen != null) return;
        if (hudEditMode) {
            hudEditMode = false;
            dragTarget = -1;
            ClientConfig.save();
            client.mouseHandler.grabMouse();
        } else {
            hudEditMode = true;
            dragTarget = -1;
            client.mouseHandler.releaseMouse();
        }
    }

    public static void stopEditMode() {
        if (hudEditMode) ClientConfig.save();
        hudEditMode = false;
        dragTarget = -1;
    }

    /**
     * Called from MouseHandlerMixin. In edit mode every left-click is consumed,
     * so moving widgets cannot accidentally break blocks or attack.
     */
    public static boolean handleMouseButton(int button, int action, double mouseX, double mouseY) {
        if (button != GLFW.GLFW_MOUSE_BUTTON_LEFT) return false;
        Minecraft client = Minecraft.getInstance();
        if (client.screen != null) return false;

        int screenW = client.getWindow().getGuiScaledWidth();
        int screenH = client.getWindow().getGuiScaledHeight();
        int pencilX = screenW - 30;
        int pencilY = screenH - 30;

        if (action == GLFW.GLFW_PRESS && inside(mouseX, mouseY, pencilX, pencilY, 22, 22)) {
            toggleEditMode(client);
            return true;
        }
        if (!hudEditMode) return false;

        if (action == GLFW.GLFW_PRESS) {
            dragTarget = -1;
            for (int i = 0; i < ModuleRegistry.HUD_WIDGET_COUNT; i++) {
                if (inside(mouseX, mouseY, BOUNDS_X[i], BOUNDS_Y[i], BOUNDS_W[i], BOUNDS_H[i])) {
                    dragTarget = i;
                    dragOffsetX = mouseX - ModuleRegistry.hudWidgetX[i];
                    dragOffsetY = mouseY - ModuleRegistry.hudWidgetY[i];
                    break;
                }
            }
            // Edit mode owns left-clicks, including empty space.
            return true;
        }
        if (action == GLFW.GLFW_RELEASE) {
            if (dragTarget >= 0) {
                dragTarget = -1;
                ClientConfig.save();
            }
            return true;
        }
        return true;
    }

    public static void handleMouseMove(double mouseX, double mouseY) {
        if (!hudEditMode || dragTarget < 0 || dragTarget >= ModuleRegistry.HUD_WIDGET_COUNT) return;
        Minecraft client = Minecraft.getInstance();
        int screenW = client.getWindow().getGuiScaledWidth();
        int screenH = client.getWindow().getGuiScaledHeight();
        ModuleRegistry.hudWidgetX[dragTarget] = clamp(
                (int) Math.round(mouseX - dragOffsetX), 0, Math.max(0, screenW - Math.max(40, BOUNDS_W[dragTarget])));
        ModuleRegistry.hudWidgetY[dragTarget] = clamp(
                (int) Math.round(mouseY - dragOffsetY), 0, Math.max(0, screenH - Math.max(30, BOUNDS_H[dragTarget])));
        // Keep legacy fields synchronized for older config readers.
        if (dragTarget == WIDGET_MODULES) {
            ModuleRegistry.hudX = ModuleRegistry.hudWidgetX[dragTarget];
            ModuleRegistry.hudY = ModuleRegistry.hudWidgetY[dragTarget];
        }
        if (dragTarget == WIDGET_FPS) {
            ModuleRegistry.hudInfoX = ModuleRegistry.hudWidgetX[dragTarget];
            ModuleRegistry.hudInfoY = ModuleRegistry.hudWidgetY[dragTarget];
        }
    }

    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }

    private static boolean inside(double mx, double my, int x, int y, int w, int h) {
        return w > 0 && h > 0 && mx >= x && my >= y && mx < x + w && my < y + h;
    }

    private static boolean visible(int widget) {
        return switch (widget) {
            case WIDGET_MODULES -> ModuleRegistry.hudShowActiveModules;
            case WIDGET_FPS -> ModuleRegistry.hudShowFps;
            case WIDGET_PING -> ModuleRegistry.hudShowPing;
            case WIDGET_COORDS -> ModuleRegistry.hudShowCoordinates;
            case WIDGET_TPS -> ModuleRegistry.hudShowTps;
            case WIDGET_DIRECTION -> ModuleRegistry.hudShowDirection;
            case WIDGET_KEYS -> ModuleRegistry.hudShowKeystrokes;
            case WIDGET_ARMOR -> ModuleRegistry.hudShowArmor;
            default -> false;
        };
    }

    private static void render(GuiGraphics graphics, net.minecraft.client.DeltaTracker tickCounter) {
        Minecraft client = Minecraft.getInstance();
        if (client.options.hideGui || client.player == null) return;

        long now = System.nanoTime();
        float delta = lastFrameNanos == 0L ? 0.016f
                : Math.max(0.0f, Math.min(0.05f, (now - lastFrameNanos) / 1_000_000_000.0f));
        lastFrameNanos = now;

        if (now >= nextSnapshotNanos) {
            refreshSnapshot(client);
            nextSnapshotNanos = now + 100_000_000L;
        }

        int style = clamp(ModuleRegistry.hudStyle, 0, 4);
        int accent = ModuleRegistry.hudAccentColor | 0xFF000000;
        updateModuleProgress(delta, style);

        for (int widget = 0; widget < ModuleRegistry.HUD_WIDGET_COUNT; widget++) {
            if (!visible(widget)) {
                BOUNDS_W[widget] = 0;
                BOUNDS_H[widget] = 0;
                continue;
            }
            if (widget == WIDGET_MODULES) renderModules(graphics, client, style, accent);
            else if (widget == WIDGET_KEYS) renderKeystrokesWidget(graphics, client, style, accent);
            else renderTextWidget(graphics, client, style, accent, widget);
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

        WIDGET_TEXT[WIDGET_FPS] = "FPS  " + client.getFps();
        WIDGET_TEXT[WIDGET_PING] = "PING  " + (ping < 0 ? "--" : ping + " ms");
        WIDGET_TEXT[WIDGET_COORDS] = "XYZ  " + formatCoordinate(client.player.getX()) + "  "
                + formatCoordinate(client.player.getY()) + "  " + formatCoordinate(client.player.getZ());
        WIDGET_TEXT[WIDGET_TPS] = "TPS  " + (estimatedServerTps < 0.0
                ? "--" : String.format(Locale.ROOT, "%.1f", estimatedServerTps));
        WIDGET_TEXT[WIDGET_DIRECTION] = "FACING  " + client.player.getDirection().getName().toUpperCase(Locale.ROOT);
        WIDGET_TEXT[WIDGET_ARMOR] = "ARMOR  " + client.player.getArmorValue();

        for (int i = 0; i < ModuleRegistry.HUD_WIDGET_COUNT; i++) {
            if (WIDGET_TEXT[i] != null) WIDGET_TEXT_WIDTH[i] = client.font.width(WIDGET_TEXT[i]);
        }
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

    private static int widgetX(int widget, int screenW, int widgetW) {
        return clamp(ModuleRegistry.hudWidgetX[widget], 0, Math.max(0, screenW - widgetW));
    }

    private static int widgetY(int widget, int screenH, int widgetH) {
        return clamp(ModuleRegistry.hudWidgetY[widget], 0, Math.max(0, screenH - widgetH));
    }

    private static void renderModules(GuiGraphics g, Minecraft client, int style, int accent) {
        int screenW = client.getWindow().getGuiScaledWidth();
        int screenH = client.getWindow().getGuiScaledHeight();
        int width = style == 3 ? 118 : 150;
        int rows = 0;
        for (int i = 0; i < MODULES.length; i++) if (MODULE_PROGRESS[i] > 0.008f) rows++;
        int rowH = style == 3 ? 13 : 16;
        int height = (style == 4 ? 13 : 24) + rows * (rowH + 2);
        int x = widgetX(WIDGET_MODULES, screenW, width);
        int y = widgetY(WIDGET_MODULES, screenH, height);

        if (style != 4 && style != 1) {
            g.fill(x, y, x + width, y + height, style == 2 ? 0xD90C101B : 0xB90C101B);
            g.fill(x, y, x + 2, y + height, accent);
            if (style == 2) border(g, x, y, x + width, y + height, withAlpha(accent, 220));
        }
        g.drawString(client.font, style == 4 ? "APEX" : "APEX  /  MODULES",
                x + (style == 4 || style == 1 ? 0 : 8), y + 5, accent, false);
        int currentY = y + (style == 4 ? 13 : 20);
        int maxTextWidth = client.font.width("APEX");
        for (int i = 0; i < MODULES.length; i++) {
            float progress = MODULE_PROGRESS[i];
            if (progress <= 0.008f) continue;
            String name = MODULE_NAMES[i];
            int textColor = withAlpha(0xFFF3F6FB, (int) (255 * progress));
            if (style == 4) {
                g.drawString(client.font, name, x, currentY, textColor, false);
                maxTextWidth = Math.max(maxTextWidth, MODULE_WIDTHS[i]);
            } else if (style == 1) {
                g.drawString(client.font, name, x + 5, currentY, textColor, false);
                maxTextWidth = Math.max(maxTextWidth, MODULE_WIDTHS[i] + 5);
            } else {
                int rowWidth = Math.min(width - 8, MODULE_WIDTHS[i] + 16);
                if (style == 2) {
                    g.fill(x + 4, currentY - 2, x + 4 + rowWidth, currentY + rowH,
                            withAlpha(accent, 30));
                } else {
                    g.fill(x + 4, currentY - 2, x + 4 + rowWidth, currentY + rowH,
                            0x75101723);
                }
                g.fill(x + 4, currentY - 2, x + 6, currentY + rowH, accent);
                g.drawString(client.font, name, x + 10, currentY, textColor, false);
                maxTextWidth = Math.max(maxTextWidth, rowWidth);
            }
            currentY += rowH + 2;
        }

        BOUNDS_X[WIDGET_MODULES] = x;
        BOUNDS_Y[WIDGET_MODULES] = y;
        BOUNDS_W[WIDGET_MODULES] = Math.max(style == 4 ? maxTextWidth : width, 42);
        BOUNDS_H[WIDGET_MODULES] = Math.max(16, height);
    }

    private static void renderTextWidget(GuiGraphics g, Minecraft client, int style, int accent, int widget) {
        String text = WIDGET_TEXT[widget];
        if (text == null) {
            BOUNDS_W[widget] = BOUNDS_H[widget] = 0;
            return;
        }
        int width = Math.max(42, WIDGET_TEXT_WIDTH[widget] + (style == 4 || style == 1 ? 0 : 18));
        int height = style == 4 || style == 1 ? 12 : 24;
        int x = widgetX(widget, client.getWindow().getGuiScaledWidth(), width);
        int y = widgetY(widget, client.getWindow().getGuiScaledHeight(), height);

        if (style != 4 && style != 1) {
            g.fill(x, y, x + width, y + height, style == 2 ? 0xD90C101B : 0xB90C101B);
            g.fill(x, y, x + 2, y + height, accent);
            if (style == 2) border(g, x, y, x + width, y + height, withAlpha(accent, 210));
        }
        g.drawString(client.font, text, x + (style == 4 || style == 1 ? 0 : 8),
                y + (height - 9) / 2, 0xFFF0F4FA, false);

        BOUNDS_X[widget] = x;
        BOUNDS_Y[widget] = y;
        BOUNDS_W[widget] = width;
        BOUNDS_H[widget] = height;
    }

    private static void renderKeystrokesWidget(GuiGraphics g, Minecraft client, int style, int accent) {
        int x = widgetX(WIDGET_KEYS, client.getWindow().getGuiScaledWidth(), 76);
        int y = widgetY(WIDGET_KEYS, client.getWindow().getGuiScaledHeight(), 43);
        boolean textOnly = style == 4 || style == 1;
        int color = textOnly ? accent : accent;
        drawKey(g, client, "W", x + 27, y, client.options.keyUp.isDown(), color, textOnly);
        drawKey(g, client, "A", x + 5, y + 21, client.options.keyLeft.isDown(), color, textOnly);
        drawKey(g, client, "S", x + 27, y + 21, client.options.keyDown.isDown(), color, textOnly);
        drawKey(g, client, "D", x + 49, y + 21, client.options.keyRight.isDown(), color, textOnly);
        BOUNDS_X[WIDGET_KEYS] = x;
        BOUNDS_Y[WIDGET_KEYS] = y;
        BOUNDS_W[WIDGET_KEYS] = 74;
        BOUNDS_H[WIDGET_KEYS] = 41;
    }

    private static void drawKey(GuiGraphics g, Minecraft client, String key, int x, int y,
                                boolean pressed, int accent, boolean textOnly) {
        if (textOnly) {
            g.drawString(client.font, key, x + 6, y + 5, pressed ? accent : 0xFFEAF0F8, false);
            return;
        }
        g.fill(x, y, x + 20, y + 18, pressed ? withAlpha(accent, 210) : 0xB90D1420);
        border(g, x, y, x + 20, y + 18, pressed ? 0xFFFFFFFF : 0xFF66758A);
        g.drawString(client.font, key, x + 7, y + 5, pressed ? 0xFF101520 : 0xFFF0F4FA, false);
    }

    private static void renderEditOverlay(GuiGraphics g, Minecraft client, int accent) {
        for (int i = 0; i < ModuleRegistry.HUD_WIDGET_COUNT; i++) {
            if (!visible(i) || BOUNDS_W[i] <= 0 || BOUNDS_H[i] <= 0) continue;
            int x = BOUNDS_X[i], y = BOUNDS_Y[i], w = BOUNDS_W[i], h = BOUNDS_H[i];
            border(g, x - 2, y - 2, x + w + 2, y + h + 2, 0xFFFF55A8);
            g.drawString(client.font, WIDGET_LABELS[i], x, Math.max(2, y - 11), 0xFFFFFFFF, true);
        }
        g.drawString(client.font, "HUD EDIT MODE  ·  Drag each widget independently, click pencil to finish",
                8, 8, 0xFFFFFFFF, true);
    }

    private static void renderPencilButton(GuiGraphics g, Minecraft client, int accent) {
        int x = client.getWindow().getGuiScaledWidth() - 30;
        int y = client.getWindow().getGuiScaledHeight() - 30;
        g.fill(x, y, x + 22, y + 22, hudEditMode ? 0xFFE83D92 : 0xD9101726);
        border(g, x, y, x + 22, y + 22, hudEditMode ? 0xFFFFFFFF : withAlpha(accent, 220));
        int c = 0xFFF8F6FA;
        // Pencil silhouette: shaft, tip and eraser; drawn from simple rectangles for launcher safety.
        g.fill(x + 7, y + 5, x + 11, y + 16, c);
        g.fill(x + 10, y + 4, x + 14, y + 15, c);
        g.fill(x + 6, y + 15, x + 10, y + 18, 0xFFFFD18A);
        g.fill(x + 12, y + 3, x + 15, y + 6, 0xFFFF9CCB);
    }

    private static int withAlpha(int color, int alpha) {
        return (Math.max(0, Math.min(255, alpha)) << 24) | (color & 0x00FFFFFF);
    }

    private static void border(GuiGraphics g, int x1, int y1, int x2, int y2, int color) {
        g.fill(x1, y1, x2, y1 + 1, color);
        g.fill(x1, y2 - 1, x2, y2, color);
        g.fill(x1, y1, x1 + 1, y2, color);
        g.fill(x2 - 1, y1, x2, y2, color);
    }
}
