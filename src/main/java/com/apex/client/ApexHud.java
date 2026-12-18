package com.apex.client;

import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.Identifier;

public final class ApexHud {
    private static float visibility;
    private static long lastFrameNanos;
    private static long lastTextUpdateNanos;
    private static String cachedFpsLine = "FPS  --";
    private static String cachedCoordinatesLine = "XYZ  --";
    private static String cachedPingLine = "PING  --";
    private static String cachedWorldTimeLine = "TIME  --:--";
    private static String cachedBiomeLine = "BIOME  --";

    private ApexHud() {}

    public static void register() {
        HudElementRegistry.addLast(
                Identifier.fromNamespaceAndPath("apex", "visual_hud"),
                ApexHud::render
        );
    }

    private static void render(GuiGraphics graphics, net.minecraft.client.DeltaTracker tickCounter) {
        Minecraft client = Minecraft.getInstance();
        if (VisualSettings.viewmodelEditorActive) {
            visibility = 0.0f;
            lastFrameNanos = System.nanoTime();
            return;
        }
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
        if (!VisualSettings.hudFade || !VisualSettings.animationsEnabled || VisualSettings.reducedMotion) {
            visibility = shouldShow ? 1.0f : 0.0f;
        } else {
            float duration = shouldShow ? 0.22f : 0.28f;
            float step = delta / duration;
            visibility = shouldShow ? Math.min(1.0f, visibility + step) : Math.max(0.0f, visibility - step);
        }
        if (visibility <= 0.005f) return;

        if (now - lastTextUpdateNanos >= 100_000_000L || lastTextUpdateNanos == 0L) {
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
            }
            lastTextUpdateNanos = now;
        }

        float phase = now / 5_000_000_000.0f;
        if (VisualSettings.hudShowFps) {
            drawHudElement(graphics, client, cachedFpsLine,
                    VisualSettings.hudFpsX, VisualSettings.hudFpsY, VisualSettings.hudFpsScale,
                    visibility, phase, 0);
        }
        if (VisualSettings.hudShowCoordinates) {
            drawHudElement(graphics, client, cachedCoordinatesLine,
                    VisualSettings.hudCoordinatesX, VisualSettings.hudCoordinatesY, VisualSettings.hudCoordinatesScale,
                    visibility, phase, 1);
        }
        if (VisualSettings.hudShowPing) {
            drawHudElement(graphics, client, cachedPingLine,
                    VisualSettings.hudPingX, VisualSettings.hudPingY, VisualSettings.hudPingScale,
                    visibility, phase, 2);
        }
        if (VisualSettings.hudShowWorldTime) {
            drawHudElement(graphics, client, cachedWorldTimeLine,
                    VisualSettings.hudWorldTimeX, VisualSettings.hudWorldTimeY, VisualSettings.hudWorldTimeScale,
                    visibility, phase, 3);
        }
        if (VisualSettings.hudShowBiome) {
            drawHudElement(graphics, client, cachedBiomeLine,
                    VisualSettings.hudBiomeX, VisualSettings.hudBiomeY, VisualSettings.hudBiomeScale,
                    visibility, phase, 4);
        }
    }

    private static void drawHudElement(GuiGraphics graphics, Minecraft client, String line,
                                       int configuredX, int configuredY, float configuredScale,
                                       float fadeVisibility, float phase, int colorIndex) {
        if (line == null || line.isEmpty()) return;

        float scale = VisualSettings.clamp(configuredScale, 0.5f, 2.5f);
        boolean background = VisualSettings.hudBackground;
        int paddingX = background ? 6 : 0;
        int paddingY = background ? 4 : 0;
        int width = client.font.width(line) + paddingX * 2 + (background ? 1 : 2);
        int height = client.font.lineHeight + paddingY * 2 + (background ? 1 : 2);

        int screenWidth = client.getWindow().getGuiScaledWidth();
        int screenHeight = client.getWindow().getGuiScaledHeight();
        int maxX = Math.max(0, screenWidth - (int) Math.ceil(width * scale));
        int maxY = Math.max(0, screenHeight - (int) Math.ceil(height * scale));
        int drawX = Math.max(0, Math.min(configuredX, maxX));
        int drawY = Math.max(0, Math.min(configuredY, maxY));

        float textVisibility = fadeVisibility * VisualSettings.hudOpacity;
        int textAlpha = Math.round(textVisibility * 255.0f);
        if (textAlpha <= 0) return;
        int textColor = VisualSettings.hudDynamicColor
                ? blend(VisualSettings.accentColor, VisualSettings.secondaryColor,
                        0.5f + 0.5f * (float) Math.sin(phase + colorIndex * 0.65f))
                : VisualSettings.accentColor;

        graphics.pose().pushMatrix();
        graphics.pose().translate(drawX, drawY);
        graphics.pose().scale(scale, scale);

        if (background) {
            int surfaceAlpha = Math.round(textVisibility * 188.0f);
            int rimAlpha = Math.round(fadeVisibility * 128.0f);
            graphics.fill(0, 0, width, height, withAlpha(0xFF0A1422, surfaceAlpha));
            graphics.fill(0, 0, width, 1, withAlpha(0xFFFFFFFF, Math.round(fadeVisibility * 48.0f)));
            graphics.fill(0, 1, 2, height, withAlpha(VisualSettings.accentColor, rimAlpha));
        }

        int shadowAlpha = Math.round(textVisibility * 145.0f);
        graphics.drawString(client.font, line, paddingX + 1, paddingY + 1,
                withAlpha(0xFF000000, shadowAlpha), false);
        graphics.drawString(client.font, line, paddingX, paddingY,
                withAlpha(textColor, textAlpha), false);
        graphics.pose().popMatrix();
    }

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
