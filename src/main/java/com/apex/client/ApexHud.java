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
            if (VisualSettings.hudShowFps) {
                cachedFpsLine = "FPS  " + client.getFps();
            }
            if (VisualSettings.hudShowCoordinates) {
                cachedCoordinatesLine = "XYZ  " + formatCoordinate(client.player.getX())
                        + "  /  " + formatCoordinate(client.player.getY())
                        + "  /  " + formatCoordinate(client.player.getZ());
            }
            if (VisualSettings.hudShowPing) {
                var connection = client.getConnection();
                var playerInfo = connection == null ? null
                        : connection.getPlayerInfo(client.player.getUUID());
                cachedPingLine = playerInfo == null ? "PING  --"
                        : "PING  " + playerInfo.getLatency() + " ms";
            }
            if (VisualSettings.hudShowWorldTime && client.level != null) {
                long ticks = Math.floorMod(client.level.getDayTime(), 24_000L);
                int hours = (int) ((ticks / 1_000L + 6L) % 24L);
                int minutes = (int) ((ticks % 1_000L) * 60L / 1_000L);
                cachedWorldTimeLine = "TIME  " + twoDigits(hours) + ":" + twoDigits(minutes);
            }
            if (VisualSettings.hudShowBiome && client.level != null) {
                String registeredName = client.level.getBiome(client.player.blockPosition()).getRegisteredName();
                int separator = registeredName.indexOf(':');
                String biomeName = separator >= 0 ? registeredName.substring(separator + 1) : registeredName;
                cachedBiomeLine = "BIOME  " + biomeName.replace('_', ' ').toUpperCase(java.util.Locale.ROOT);
            }
            lastTextUpdateNanos = now;
        }

        String firstLine = null;
        String secondLine = null;
        String thirdLine = null;
        String fourthLine = null;
        String fifthLine = null;
        if (VisualSettings.hudShowFps) firstLine = cachedFpsLine;
        if (VisualSettings.hudShowCoordinates) {
            if (firstLine == null) firstLine = cachedCoordinatesLine;
            else if (secondLine == null) secondLine = cachedCoordinatesLine;
            else if (thirdLine == null) thirdLine = cachedCoordinatesLine;
            else if (fourthLine == null) fourthLine = cachedCoordinatesLine;
            else fifthLine = cachedCoordinatesLine;
        }
        if (VisualSettings.hudShowPing) {
            if (firstLine == null) firstLine = cachedPingLine;
            else if (secondLine == null) secondLine = cachedPingLine;
            else if (thirdLine == null) thirdLine = cachedPingLine;
            else if (fourthLine == null) fourthLine = cachedPingLine;
            else fifthLine = cachedPingLine;
        }
        if (VisualSettings.hudShowWorldTime) {
            if (firstLine == null) firstLine = cachedWorldTimeLine;
            else if (secondLine == null) secondLine = cachedWorldTimeLine;
            else if (thirdLine == null) thirdLine = cachedWorldTimeLine;
            else if (fourthLine == null) fourthLine = cachedWorldTimeLine;
            else fifthLine = cachedWorldTimeLine;
        }
        if (VisualSettings.hudShowBiome) {
            if (firstLine == null) firstLine = cachedBiomeLine;
            else if (secondLine == null) secondLine = cachedBiomeLine;
            else if (thirdLine == null) thirdLine = cachedBiomeLine;
            else if (fourthLine == null) fourthLine = cachedBiomeLine;
            else fifthLine = cachedBiomeLine;
        }
        if (firstLine == null) return;

        int lineCount = fifthLine != null ? 5 : fourthLine != null ? 4
                : thirdLine != null ? 3 : secondLine != null ? 2 : 1;
        int maxWidth = Math.max(client.font.width(firstLine),
                Math.max(secondLine == null ? 0 : client.font.width(secondLine),
                Math.max(thirdLine == null ? 0 : client.font.width(thirdLine),
                Math.max(fourthLine == null ? 0 : client.font.width(fourthLine),
                        fifthLine == null ? 0 : client.font.width(fifthLine)))));
        int rowHeight = client.font.lineHeight + 5;
        int totalHeight = lineCount * rowHeight + 8;

        int guiWidth = client.getWindow().getGuiScaledWidth();
        int guiHeight = client.getWindow().getGuiScaledHeight();
        boolean background = VisualSettings.hudBackground;
        float scale = VisualSettings.hudScale;
        int leftExtent = background ? -7 : 0;
        int topExtent = background ? -5 : 0;
        int rightExtent = background ? maxWidth + 22 : maxWidth + 2;
        int bottomExtent = background ? totalHeight
                : (lineCount - 1) * rowHeight + client.font.lineHeight;
        int minX = (int) Math.ceil(-leftExtent * scale);
        int minY = (int) Math.ceil(-topExtent * scale);
        int maxX = Math.max(minX, guiWidth - (int) Math.ceil(rightExtent * scale));
        int maxY = Math.max(minY, guiHeight - (int) Math.ceil(bottomExtent * scale));
        int drawX = Math.max(minX, Math.min(VisualSettings.hudX, maxX));
        int drawY = Math.max(minY, Math.min(VisualSettings.hudY, maxY));

        graphics.pose().pushMatrix();
        graphics.pose().translate(drawX, drawY);
        graphics.pose().scale(scale, scale);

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
        float textVisibility = visibility * VisualSettings.hudOpacity;
        drawHudLine(graphics, client, firstLine, 0, rowHeight, textVisibility, phase);
        if (secondLine != null) {
            drawHudLine(graphics, client, secondLine, 1, rowHeight, textVisibility, phase);
        }
        if (thirdLine != null) {
            drawHudLine(graphics, client, thirdLine, 2, rowHeight, textVisibility, phase);
        }
        if (fourthLine != null) {
            drawHudLine(graphics, client, fourthLine, 3, rowHeight, textVisibility, phase);
        }
        if (fifthLine != null) {
            drawHudLine(graphics, client, fifthLine, 4, rowHeight, textVisibility, phase);
        }

        graphics.pose().popMatrix();
    }

    private static void drawHudLine(GuiGraphics graphics, Minecraft client, String line,
                                    int index, int rowHeight, float visibility, float phase) {
        int color = VisualSettings.hudDynamicColor
                ? blend(VisualSettings.accentColor, VisualSettings.secondaryColor,
                        0.5f + 0.5f * (float) Math.sin(phase + index * 0.65f))
                : VisualSettings.accentColor;
        color = withAlpha(color, Math.round(visibility * 255.0f));
        int y = index * rowHeight;
        int shadow = withAlpha(0xFF000000, Math.round(visibility * 145.0f));
        graphics.drawString(client.font, line, 2, y + 1, shadow, false);
        graphics.drawString(client.font, line, 1, y, color, false);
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