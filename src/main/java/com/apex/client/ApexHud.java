package com.apex.client;

import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import org.lwjgl.glfw.GLFW;

import java.util.EnumMap;

public final class ApexHud {
    private static final EnumMap<HudElementId, Float> VISIBILITY = new EnumMap<>(HudElementId.class);
    private static final int CLICK_CAPACITY = 128;
    private static final long CLICK_WINDOW_NANOS = 1_000_000_000L;
    private static final long CLICK_FLASH_NANOS = 180_000_000L;
    private static final EquipmentSlot[] ARMOR_SLOTS = {
            EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET
    };
    private static final String[] ARMOR_LABELS = {"H", "C", "L", "B"};
    private static final String[] DIRECTIONS = {"S", "SW", "W", "NW", "N", "NE", "E", "SE"};
    private static final long[] LEFT_CLICKS = new long[CLICK_CAPACITY];
    private static final long[] RIGHT_CLICKS = new long[CLICK_CAPACITY];
    private static int leftWrite, rightWrite, leftCount, rightCount;
    private static long lastLeftClickNanos, lastRightClickNanos;
    private static int cachedLeftCps, cachedRightCps;
    private static long lastFrameNanos;
    private static long lastTextUpdateNanos;
    private static String cachedFpsLine = "FPS  --";
    private static String cachedCoordinatesLine = "XYZ  --";
    private static String cachedPingLine = "PING  --";
    private static String cachedWorldTimeLine = "TIME  --:--";
    private static String cachedBiomeLine = "BIOME  --";
    private static String cachedCpsLine = "LMB  0 CPS     RMB  0 CPS";
    private static String cachedDirectionLine = "DIR  --";
    private static String cachedArmorLine = "ARMOR  --";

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

    /** Called by the mouse input mixin; menu clicks are deliberately excluded. */
    public static void recordMouseClick(int button) {
        Minecraft client = Minecraft.getInstance();
        if (!VisualSettings.hudEnabled || !VisualSettings.hudElement(HudElementId.CPS).enabled
                || client.player == null || client.screen != null || client.isPaused()) return;
        long now = System.nanoTime();
        if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            LEFT_CLICKS[leftWrite] = now;
            leftWrite = (leftWrite + 1) % CLICK_CAPACITY;
            leftCount = Math.min(CLICK_CAPACITY, leftCount + 1);
            lastLeftClickNanos = now;
        } else if (button == GLFW.GLFW_MOUSE_BUTTON_RIGHT) {
            RIGHT_CLICKS[rightWrite] = now;
            rightWrite = (rightWrite + 1) % CLICK_CAPACITY;
            rightCount = Math.min(CLICK_CAPACITY, rightCount + 1);
            lastRightClickNanos = now;
        }
    }

    private static int recentClicks(long[] samples, int write, int count, long now) {
        int recent = 0;
        for (int i = 0; i < count; i++) {
            int index = Math.floorMod(write - 1 - i, CLICK_CAPACITY);
            long age = now - samples[index];
            if (age >= 0L && age <= CLICK_WINDOW_NANOS) recent++;
            else if (age > CLICK_WINDOW_NANOS) break;
        }
        return recent;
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
        boolean masterVisible = VisualSettings.hudEnabled
                && (!client.options.hideGui || VisualSettings.hudEditorActive);
        if (masterVisible) updateTelemetry(client, now);

        float phase = now / 5_000_000_000.0f;
        for (HudElementId id : HudElementId.values()) {
            HudElementSettings settings = VisualSettings.hudElement(id);
            boolean targetVisible = masterVisible && settings.enabled;
            boolean animate = settings.fade && VisualSettings.hudFade
                    && VisualSettings.animationsEnabled && !VisualSettings.reducedMotion
                    && !VisualSettings.lightweightUi;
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
        updateTelemetry(client, now, null);
    }

    private static void updateTelemetry(Minecraft client, long now, HudElementId selectedForPreview) {
        if (now - lastTextUpdateNanos < 100_000_000L && lastTextUpdateNanos != 0L) return;

        if (needsTelemetry(HudElementId.FPS, selectedForPreview)) {
            cachedFpsLine = "FPS  " + client.getFps();
        }
        if (needsTelemetry(HudElementId.COORDINATES, selectedForPreview)) {
            cachedCoordinatesLine = "XYZ  " + formatCoordinate(client.player.getX())
                    + "  /  " + formatCoordinate(client.player.getY())
                    + "  /  " + formatCoordinate(client.player.getZ());
        }
        if (needsTelemetry(HudElementId.PING, selectedForPreview)) {
            var connection = client.getConnection();
            var playerInfo = connection == null ? null
                    : connection.getPlayerInfo(client.player.getUUID());
            cachedPingLine = playerInfo == null ? "PING  --"
                    : "PING  " + playerInfo.getLatency() + " ms";
        }

        if (client.level != null && needsTelemetry(HudElementId.WORLD_TIME, selectedForPreview)) {
            long ticks = Math.floorMod(client.level.getDayTime(), 24_000L);
            int hours = (int) ((ticks / 1_000L + 6L) % 24L);
            int minutes = (int) ((ticks % 1_000L) * 60L / 1_000L);
            cachedWorldTimeLine = "TIME  " + twoDigits(hours) + ":" + twoDigits(minutes);
        } else if (client.level == null && needsTelemetry(HudElementId.WORLD_TIME, selectedForPreview)) {
            cachedWorldTimeLine = "TIME  --:--";
        }

        if (client.level != null && needsTelemetry(HudElementId.BIOME, selectedForPreview)) {
            String registeredName = client.level.getBiome(client.player.blockPosition()).getRegisteredName();
            int separator = registeredName.indexOf(':');
            String biomeName = separator >= 0 ? registeredName.substring(separator + 1) : registeredName;
            cachedBiomeLine = "BIOME  " + biomeName.replace('_', ' ').toUpperCase(java.util.Locale.ROOT);
        } else if (client.level == null && needsTelemetry(HudElementId.BIOME, selectedForPreview)) {
            cachedBiomeLine = "BIOME  --";
        }

        if (needsTelemetry(HudElementId.CPS, selectedForPreview)) {
            cachedLeftCps = recentClicks(LEFT_CLICKS, leftWrite, leftCount, now);
            cachedRightCps = recentClicks(RIGHT_CLICKS, rightWrite, rightCount, now);
            cachedCpsLine = "LMB  " + cachedLeftCps + " CPS     RMB  " + cachedRightCps + " CPS";
        }

        if (needsTelemetry(HudElementId.DIRECTION, selectedForPreview)) {
            float yaw = client.player.getYRot();
            int directionIndex = Math.floorMod(Math.round(yaw / 45.0f), 8);
            int degrees = Math.floorMod(Math.round(yaw), 360);
            cachedDirectionLine = "DIR  " + DIRECTIONS[directionIndex] + "  ·  " + degrees + "°";
        }

        if (needsTelemetry(HudElementId.ARMOR_STATUS, selectedForPreview)) {
            cachedArmorLine = "ARMOR  " + armorPercent(client.player.getItemBySlot(EquipmentSlot.HEAD))
                    + "  " + armorPercent(client.player.getItemBySlot(EquipmentSlot.CHEST))
                    + "  " + armorPercent(client.player.getItemBySlot(EquipmentSlot.LEGS))
                    + "  " + armorPercent(client.player.getItemBySlot(EquipmentSlot.FEET));
        }
        lastTextUpdateNanos = now;
    }

    private static boolean needsTelemetry(HudElementId id, HudElementId selectedForPreview) {
        return id == selectedForPreview || VisualSettings.hudElement(id).enabled;
    }

    private static String armorPercent(ItemStack stack) {
        if (stack.isEmpty()) return "--";
        if (!stack.isDamageableItem() || stack.getMaxDamage() <= 0) return "100%";
        int remaining = Math.max(0, stack.getMaxDamage() - stack.getDamageValue());
        return Math.round(remaining * 100.0f / stack.getMaxDamage()) + "%";
    }

    public static String textFor(HudElementId id) {
        return switch (id) {
            case FPS -> cachedFpsLine;
            case COORDINATES -> cachedCoordinatesLine;
            case PING -> cachedPingLine;
            case WORLD_TIME -> cachedWorldTimeLine;
            case BIOME -> cachedBiomeLine;
            case CPS -> cachedCpsLine;
            case KEYSTROKES -> "KEYSTROKES";
            case ATTACK_COOLDOWN -> "ATTACK COOLDOWN";
            case DIRECTION -> cachedDirectionLine;
            case ARMOR_STATUS -> cachedArmorLine;
        };
    }

    /** Exact bounds shared by live drawing, editor selection, and direct-drag hit-testing. */
    public static HudBounds getBounds(Minecraft client, HudElementId id) {
        if (client == null || client.player == null) return null;
        HudElementSettings settings = VisualSettings.hudElement(id);
        float scale = VisualSettings.clamp(settings.scale, 0.5f, 2.5f);
        int width;
        int height;
        if (id == HudElementId.KEYSTROKES) {
            width = 97;
            height = 84;
        } else if (id == HudElementId.CPS) {
            width = 132;
            height = 23;
        } else if (id == HudElementId.ATTACK_COOLDOWN) {
            width = 112;
            height = 25;
        } else if (id == HudElementId.ARMOR_STATUS) {
            width = 132;
            height = 31;
        } else {
            String line = visibleText(client, id, settings);
            if (line.isEmpty()) return null;
            int paddingX = settings.backgroundEnabled ? 6 : 0;
            int paddingY = settings.backgroundEnabled ? 4 : 0;
            width = Math.max(1, client.font.width(line) + paddingX * 2
                    + (settings.backgroundEnabled ? 1 : 2));
            height = Math.max(1, client.font.lineHeight + paddingY * 2
                    + (settings.backgroundEnabled ? 1 : 2));
        }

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
        if (client.font.width(line) > availableWidth) line = client.font.plainSubstrByWidth(line, availableWidth);
        return line;
    }

    /** Draw the real widgets at their configured screen coordinates while the editor is open. */
    public static void renderEditorPreview(GuiGraphics graphics, HudElementId selected) {
        Minecraft client = Minecraft.getInstance();
        if (client.player == null) return;
        long now = System.nanoTime();
        updateTelemetry(client, now, selected);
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

        graphics.pose().pushMatrix();
        graphics.pose().translate(bounds.x(), bounds.y());
        graphics.pose().scale(scale, scale);

        if (settings.backgroundEnabled && backgroundVisibility > 0.005f) {
            com.apex.client.gui.ApexEditorComponents.drawFrostedOverlay(
                    graphics, 0, 0, bounds.width(), bounds.height(),
                    backgroundVisibility, baseColor);
        }

        if (id == HudElementId.CPS) {
            drawCpsWidget(graphics, client, baseColor, textAlpha);
        } else if (id == HudElementId.KEYSTROKES) {
            drawKeystrokes(graphics, client, baseColor, textAlpha);
        } else if (id == HudElementId.ATTACK_COOLDOWN) {
            drawAttackCooldown(graphics, client, baseColor, textAlpha);
        } else if (id == HudElementId.ARMOR_STATUS) {
            drawArmorBars(graphics, client, baseColor, textAlpha);
        } else {
            String line = visibleText(client, id, settings);
            if (textAlpha > 0) {
                int shadowAlpha = Math.round(textVisibility * 145.0f);
                graphics.drawString(client.font, line, paddingX + 1, paddingY + 1,
                        withAlpha(0xFF000000, shadowAlpha), false);
                graphics.drawString(client.font, line, paddingX, paddingY,
                        withAlpha(baseColor, textAlpha), false);
            }
        }
        graphics.pose().popMatrix();
    }

    private static void drawCpsWidget(GuiGraphics g, Minecraft client, int color, int alpha) {
        long now = System.nanoTime();
        int left = cachedLeftCps;
        int right = cachedRightCps;
        boolean leftActive = now - lastLeftClickNanos <= CLICK_FLASH_NANOS;
        boolean rightActive = now - lastRightClickNanos <= CLICK_FLASH_NANOS;
        g.drawString(client.font, "CLICK RATE", 2, 1,
                withAlpha(0xFFFFFFFF, Math.min(alpha, 205)), false);
        drawCpsChip(g, client, "LMB", left, 2, 13, leftActive, color, alpha);
        drawCpsChip(g, client, "RMB", right, 68, 13, rightActive, color, alpha);
    }

    private static void drawCpsChip(GuiGraphics g, Minecraft client, String label, int cps,
                                    int x, int y, boolean active, int color, int alpha) {
        int fill = active ? withAlpha(color, Math.round(alpha * 0.82f))
                : withAlpha(0xFF172433, Math.round(alpha * 0.82f));
        com.apex.client.gui.ApexEditorComponents.drawRounded(g, x, y, x + 62, y + 10, 4, fill);
        if (active) {
            g.fill(x + 5, y + 1, x + 57, y + 2, withAlpha(0xFFFFFFFF, Math.round(alpha * 0.34f)));
        }
        int textColor = active ? withAlpha(0xFFFFFFFF, alpha)
                : withAlpha(0xFFE0EAF4, Math.round(alpha * 0.85f));
        String value = Integer.toString(cps);
        g.drawString(client.font, label, x + 4, y + 1, textColor, false);
        g.drawString(client.font, value, x + 62 - client.font.width(value) - 4,
                y + 1, textColor, false);
    }

    private static void drawKeystrokes(GuiGraphics g, Minecraft client, int baseColor, int alpha) {
        drawKey(g, client, "W", 1, 0, client.options.keyUp.isDown(), baseColor, alpha);
        drawKey(g, client, "A", 0, 1, client.options.keyLeft.isDown(), baseColor, alpha);
        drawKey(g, client, "S", 1, 1, client.options.keyDown.isDown(), baseColor, alpha);
        drawKey(g, client, "D", 2, 1, client.options.keyRight.isDown(), baseColor, alpha);
        drawKey(g, client, "LMB", 0, 2, client.mouseHandler.isLeftPressed(), baseColor, alpha);
        drawKey(g, client, "RMB", 1, 2, client.mouseHandler.isRightPressed(), baseColor, alpha);
        drawKey(g, client, "SHF", 0, 3, client.options.keyShift.isDown(), baseColor, alpha);
        drawKey(g, client, "SPR", 1, 3, client.options.keySprint.isDown(), baseColor, alpha);
        drawKey(g, client, "SPC", 2, 3, client.options.keyJump.isDown(), baseColor, alpha);
        g.drawString(client.font, "KEYSTROKES", 2, 1, withAlpha(0xFFFFFFFF, Math.min(alpha, 205)), false);
    }

    private static void drawKey(GuiGraphics g, Minecraft client, String label, int column, int row,
                                boolean down, int activeColor, int alpha) {
        int x = 2 + column * 24;
        int y = 14 + row * 18;
        int fill = down ? withAlpha(activeColor, Math.round(alpha * 0.88f))
                : withAlpha(0xFF172433, Math.round(alpha * 0.82f));
        int rim = down ? withAlpha(activeColor, Math.round(alpha * 0.95f))
                : withAlpha(0xFF8495A8, Math.round(alpha * 0.38f));
        com.apex.client.gui.ApexEditorComponents.drawRounded(g, x, y, x + 22, y + 15, 4, fill);
        com.apex.client.gui.ApexEditorComponents.drawRounded(g, x, y, x + 22, y + 2, 4, rim);
        if (down) {
            g.fill(x + 5, y + 2, x + 17, y + 3, withAlpha(0xFFFFFFFF, Math.round(alpha * 0.30f)));
        }
        int text = down ? withAlpha(0xFFFFFFFF, alpha) : withAlpha(0xFFE0EAF4, Math.round(alpha * 0.78f));
        int labelWidth = client.font.width(label);
        g.drawString(client.font, label, x + Math.max(1, (22 - labelWidth) / 2),
                y + 4, text, false);
    }

    private static void drawAttackCooldown(GuiGraphics g, Minecraft client, int color, int alpha) {
        float progress = Math.max(0.0f, Math.min(1.0f, client.player.getAttackStrengthScale(0.0f)));
        int percent = Math.round(progress * 100.0f);
        g.drawString(client.font, "ATTACK", 2, 1, withAlpha(0xFFFFFFFF, alpha), false);
        String value = percent + "%";
        g.drawString(client.font, value, 110 - client.font.width(value), 1,
                withAlpha(color, alpha), false);
        com.apex.client.gui.ApexEditorComponents.drawRounded(g, 2, 15, 110, 22, 3,
                withAlpha(0xFF172433, Math.round(alpha * 0.78f)));
        int fill = Math.round(108 * progress);
        if (fill > 0) com.apex.client.gui.ApexEditorComponents.drawRounded(g, 2, 15,
                2 + fill, 22, 3, withAlpha(color, alpha));
    }

    private static void drawArmorBars(GuiGraphics g, Minecraft client, int color, int alpha) {
        g.drawString(client.font, "ARMOR DURABILITY", 2, 1, withAlpha(0xFFFFFFFF, alpha), false);
        for (int i = 0; i < ARMOR_SLOTS.length; i++) {
            ItemStack stack = client.player.getItemBySlot(ARMOR_SLOTS[i]);
            float remaining = stack.isEmpty() || !stack.isDamageableItem() || stack.getMaxDamage() <= 0
                    ? (stack.isEmpty() ? 0.0f : 1.0f)
                    : Math.max(0.0f, 1.0f - stack.getDamageValue() / (float) stack.getMaxDamage());
            int x = 2 + i * 32;
            g.drawString(client.font, ARMOR_LABELS[i], x, 14, withAlpha(0xFFFFFFFF, alpha), false);
            com.apex.client.gui.ApexEditorComponents.drawRounded(g, x + 8, 17, x + 30, 23, 3,
                    withAlpha(0xFF172433, Math.round(alpha * 0.78f)));
            int fill = Math.round(22 * remaining);
            if (fill > 0) {
                int barColor = remaining > 0.5f ? color : remaining > 0.2f
                        ? 0xFFFFC857 : 0xFFFF6262;
                com.apex.client.gui.ApexEditorComponents.drawRounded(g, x + 8, 17,
                        x + 8 + fill, 23, 3, withAlpha(barColor, alpha));
            }
        }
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
