package com.apex.client;

import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.Identifier;

import java.util.EnumMap;

public final class ApexHud {
    private static final EnumMap<HudElementId, Float> VISIBILITY = new EnumMap<>(HudElementId.class);
    private static long lastFrameNanos;
    private static long lastTextUpdateNanos;
    private static String cachedFpsLine = "FPS  --";
    private static String cachedCoordinatesLine = "XYZ  --";
    private static String cachedPingLine = "PING  --";
    private static String cachedWorldTimeLine = "TIME  --:--";
    private static String cachedBiomeLine = "BIOME  --";

    static {
        for (HudElementId id : HudElementId.values()) VISIBILITY.put(id, 0.0f);
    }

    private ApexHud() {}

    public static void register() {
        HudElementRegistry.addLast(
                Identifier.fromNamespaceAndPath("apex", "visual_hud"),
                ApexHud::render
        );
    }

    private static void render(GuiGraphics graphics, net.minecraft.client.DeltaTracker tickCounter) {
        Minecraft client = Minecraft.getInstance();
        long now = System.nanoTime();
        if (VisualSettings.viewmodelEditorActive || VisualSettings.hudEditorActive
                || client.player == null) {
            resetVisibility();
            lastFrameNanos = now;
            return;
        }

        float delta = lastFrameNanos == 0L ? 0.016f
                : Math.max(0.0f, Math.min(0.05f, (now - lastFrameNanos) / 1_000_000_000.0f));
        lastFrameNanos = now;
        updateTelemetry(client, now);

        // addLast HUD layers are not gated by vanilla hideGui; retain Apex elements only in its editor.
        boolean masterVisible = VisualSettings.hudEnabled
                && (!client.options.hideGui || VisualSettings.hudEditorActive);
        float phase = now / 5_000_000_000.0f;

        for (HudElementId id : HudElementId.values()) {
            HudElementSettings settings = VisualSettings.hudElement(id);
            boolean targetVisible = masterVisible && settings.enabled;
            boolean animate = settings.fade && VisualSettings.hudFade
                    && VisualSettings.animationsEnabled && !VisualSettings.reducedMotion;
            float value = VISIBILITY.getOrDefault(id, 0.0f);

            if (!animate) {
                value = targetVisible ? 1.0f : 0.0f;
            } else {
                float duration = targetVisible ? 0.22f : 0.28f;
                float step = delta / duration;
                value = targetVisible ? Math.min(1.0f, value + step) : Math.max(0.0f, value - step);
            }
            VISIBILITY.put(id, value);
            if (value > 0.005f) drawHudElement(graphics, client, id, settings, value, phase, false);
        }
    }

    private static void resetVisibility() {
        for (HudElementId id : HudElementId.values()) VISIBILITY.put(id, 0.0f);
    }

    private static void updateTelemetry(Minecraft client, long now) {
        if (now - lastTextUpdateNanos < 100_000_000L && lastTextUpdateNanos != 0L) return;

        cachedFpsLine = "FPS  " + client.getFps();
        cachedCoordinatesLine = "XYZ  " + formatCoordinate(client.player.getX())
                + "  /  " + formatCoordinate(client.player.getY())
                + "  /  " + formatCoordinate(client.player.getZ());

        var connection = client.getConnection();
        var playerInfo = connection == null ? null
                : connection.getPlayerInfo(client.player.getUUID());
        cachedPingLine = playerInfo == null ? "PING  --"
                : "PING  " + playerInfo.getLatency() + " ms";

        if (client.level != null) {
            long ticks = Math.floorMod(client.level.getDayTime(), 24_000L);
            int hours = (int) ((ticks / 1_000L + 6L) % 24L);
            int minutes = (int) ((ticks % 1_000L) * 60L / 1_000L);
            cachedWorldTimeLine = "TIME  " + twoDigits(hours) + ":" + twoDigits(minutes);

            String registeredName = client.level.getBiome(client.player.blockPosition()).getRegisteredName();
            int separator = registeredName.indexOf(':');
            String biomeName = separator >= 0 ? registeredName.substring(separator + 1) : registeredName;
            cachedBiomeLine = "BIOME  " + biomeName.replace('_', ' ').toUpperCase(java.util.Locale.ROOT);
        } else {
            cachedWorldTimeLine = "TIME  --:--";
            cachedBiomeLine = "BIOME  --";
        }
        lastTextUpdateNanos = now;
    }

    public static String textFor(HudElementId id) {
        return switch (id) {
            case FPS -> cachedFpsLine;
            case COORDINATES -> cachedCoordinatesLine;
            case PING -> cachedPingLine;
            case WORLD_TIME -> cachedWorldTimeLine;
            case BIOME -> cachedBiomeLine;
        };
    }

    /** Exact bounds shared by live drawing, editor selection, and direct-drag hit-testing. */
    public static HudBounds getBounds(Minecraft client, HudElementId id) {
        if (client == null || client.player == null) return null;
        HudElementSettings settings = VisualSettings.hudElement(id);
        String line = visibleText(client, id, settings);
        if (line.isEmpty()) return null;

        float scale = VisualSettings.clamp(settings.scale, 0.5f, 2.5f);
        int paddingX = settings.backgroundEnabled ? 6 : 0;
        int paddingY = settings.backgroundEnabled ? 4 : 0;
        int width = Math.max(1, client.font.width(line) + paddingX * 2
                + (settings.backgroundEnabled ? 1 : 2));
        int height = Math.max(1, client.font.lineHeight + paddingY * 2
                + (settings.backgroundEnabled ? 1 : 2));
        int screenWidth = client.getWindow().getGuiScaledWidth();
        int screenHeight = client.getWindow().getGuiScaledHeight();
        int renderWidth = Math.max(1, (int) Math.ceil(width * scale));
        int renderHeight = Math.max(1, (int) Math.ceil(height * scale));
        int maxLeft = Math.max(0, screenWidth - renderWidth);
        int maxTop = Math.max(0, screenHeight - renderHeight);
        int desiredLeft = switch (settings.alignment) {
            case 1 -> settings.x - renderWidth / 2;
            case 2 -> settings.x - renderWidth;
            default -> settings.x;
        };
        int left = Math.max(0, Math.min(desiredLeft, maxLeft));
        int top = Math.max(0, Math.min(settings.y, maxTop));
        int anchorX = switch (settings.alignment) {
            case 1 -> left + renderWidth / 2;
            case 2 -> left + renderWidth;
            default -> left;
        };
        return new HudBounds(left, top, width, height, renderWidth, renderHeight, anchorX, top);
    }

    private static String visibleText(Minecraft client, HudElementId id, HudElementSettings settings) {
        String line = textFor(id);
        float scale = VisualSettings.clamp(settings.scale, 0.5f, 2.5f);
        int padding = settings.backgroundEnabled ? 12 : 2;
        int availableWidth = Math.max(1,
                (int) Math.floor(client.getWindow().getGuiScaledWidth() / (double) Math.max(0.5f, scale)) - padding);
        if (client.font.width(line) > availableWidth) {
            line = client.font.plainSubstrByWidth(line, availableWidth);
        }
        return line;
    }

    /**
     * Draw the real widgets at their configured screen coordinates during HUD editing.
     * This intentionally ignores Minecraft's hideGui flag: vanilla HUD elements are hidden,
     * while the editor still needs the actual Apex elements visible and draggable.
     */
    public static void renderEditorPreview(GuiGraphics graphics, HudElementId selected) {
        Minecraft client = Minecraft.getInstance();
        if (client.player == null) return;
        long now = System.nanoTime();
        updateTelemetry(client, now);
        float phase = now / 5_000_000_000.0f;
        for (HudElementId id : HudElementId.values()) {
            HudElementSettings settings = VisualSettings.hudElement(id);
            boolean enabledInGame = VisualSettings.hudEnabled && settings.enabled;
            if (!enabledInGame && id != selected) continue;
            drawHudElement(graphics, client, id, settings, 1.0f, phase, true);
        }
    }

    private static void drawHudElement(GuiGraphics graphics, Minecraft client, HudElementId id,
                                       HudElementSettings settings, float visibility, float phase,
                                       boolean editorPreview) {
        HudBounds bounds = getBounds(client, id);
        if (bounds == null) return;

        float scale = VisualSettings.clamp(settings.scale, 0.5f, 2.5f);
        float previewOpacity = editorPreview ? Math.max(settings.opacity, 0.62f) : settings.opacity;
        float previewBackgroundOpacity = editorPreview
                ? Math.max(settings.backgroundOpacity, 0.42f) : settings.backgroundOpacity;
        float textVisibility = visibility * previewOpacity;
        float backgroundVisibility = visibility * previewBackgroundOpacity;
        int textAlpha = Math.round(textVisibility * 255.0f);
        int backgroundAlpha = Math.round(backgroundVisibility * 188.0f);
        int paddingX = settings.backgroundEnabled ? 6 : 0;
        int paddingY = settings.backgroundEnabled ? 4 : 0;

        int baseColor;
        if (!settings.useThemeColor) {
            baseColor = settings.textColor;
        } else if (settings.dynamicColor) {
            baseColor = blend(VisualSettings.accentColor, VisualSettings.secondaryColor,
                    0.5f + 0.5f * (float) Math.sin(phase + id.ordinal() * 0.65f));
        } else {
            baseColor = VisualSettings.accentColor;
        }
        String line = visibleText(client, id, settings);

        graphics.pose().pushMatrix();
        graphics.pose().translate(bounds.x(), bounds.y());
        graphics.pose().scale(scale, scale);

        if (settings.backgroundEnabled && backgroundAlpha > 0) {
            graphics.fill(0, 0, bounds.width(), bounds.height(),
                    withAlpha(0xFF0A1422, backgroundAlpha));
            graphics.fill(0, 0, bounds.width(), 1,
                    withAlpha(0xFFFFFFFF, Math.round(backgroundVisibility * 46.0f)));
            graphics.fill(0, 1, 2, bounds.height(),
                    withAlpha(baseColor, Math.round(backgroundVisibility * 128.0f)));
            graphics.fill(0, bounds.height() - 1, bounds.width(), bounds.height(),
                    withAlpha(0xFFFFFFFF, Math.round(backgroundVisibility * 26.0f)));
        }

        if (textAlpha > 0) {
            int shadowAlpha = Math.round(textVisibility * 145.0f);
            graphics.drawString(client.font, line, paddingX + 1, paddingY + 1,
                    withAlpha(0xFF000000, shadowAlpha), false);
            graphics.drawString(client.font, line, paddingX, paddingY,
                    withAlpha(baseColor, textAlpha), false);
        }
        graphics.pose().popMatrix();
    }

    public record HudBounds(int x, int y, int width, int height,
                            int renderWidth, int renderHeight,
                            int anchorX, int anchorY) {}

    private static String twoDigits(int value) {
        return value < 10 ? "0" + value : Integer.toString(value);
    }

    private static String formatCoordinate(double value) {
        long tenths = Math.round(value * 10.0);
        long whole = tenths / 10L;
        int decimal = (int) Math.abs(tenths % 10L);
        return (tenths < 0 ? "-" : "") + Math.abs(whole) + "." + decimal;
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
