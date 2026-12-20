package com.apex.client;

import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;

/** Independently positioned equipment HUD using Minecraft's actual item renderer. */
public final class ApexArmorHud {
    private static final int ROW_COUNT = 6;
    private static final ItemStack[] STACKS = new ItemStack[ROW_COUNT];
    private static final boolean[] INCLUDED = new boolean[ROW_COUNT];
    private static final float[] SMOOTHED = {-1, -1, -1, -1, -1, -1};
    private static final EquipmentSlot[] ARMOR_SLOTS = {
            EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET
    };

    public record Bounds(int x, int y, int width, int height,
                         int renderWidth, int renderHeight) {}

    private ApexArmorHud() {}

    public static void register() {
        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("apex", "armor_hud"), ApexArmorHud::render);
    }

    private static void collectRows(Minecraft client) {
        if (client == null || client.player == null) {
            for (int i = 0; i < ROW_COUNT; i++) {
                STACKS[i] = ItemStack.EMPTY;
                INCLUDED[i] = false;
            }
            return;
        }
        for (int i = 0; i < 4; i++) {
            boolean enabled = switch (i) {
                case 0 -> VisualSettings.armorHudHelmetEnabled;
                case 1 -> VisualSettings.armorHudChestEnabled;
                case 2 -> VisualSettings.armorHudLeggingsEnabled;
                default -> VisualSettings.armorHudBootsEnabled;
            };
            ItemStack stack = client.player.getItemBySlot(ARMOR_SLOTS[i]);
            STACKS[i] = stack;
            INCLUDED[i] = enabled && (!VisualSettings.armorHudHideEmptySlots || !stack.isEmpty());
        }
        ItemStack main = client.player.getMainHandItem();
        STACKS[4] = main;
        INCLUDED[4] = VisualSettings.armorHudShowMainHand && VisualSettings.armorHudMainHandEnabled
                && (!VisualSettings.armorHudHideEmptySlots || !main.isEmpty());
        ItemStack off = client.player.getOffhandItem();
        STACKS[5] = off;
        INCLUDED[5] = VisualSettings.armorHudShowOffhand && VisualSettings.armorHudOffhandEnabled
                && (!VisualSettings.armorHudHideEmptySlots || !off.isEmpty());
    }

    private static int includedCount() {
        int count = 0;
        for (boolean visible : INCLUDED) if (visible) count++;
        return count;
    }

    public static Bounds getBounds(Minecraft client) {
        if (client == null || client.player == null) return null;
        collectRows(client);
        int count = Math.max(1, includedCount());
        int icon = VisualSettings.armorHudIconSize;
        int textHeight = VisualSettings.armorHudDurabilityNumbers
                ? Math.max(8, Math.round(client.font.lineHeight * VisualSettings.armorHudTextScale)) : 0;
        int barHeight = VisualSettings.armorHudDurability ? VisualSettings.armorHudBarThickness : 0;
        int barWidth = VisualSettings.armorHudDurability ? VisualSettings.armorHudBarWidth : 0;
        int width;
        int height;
        if (VisualSettings.armorHudVerticalLayout) {
            int numberWidth = VisualSettings.armorHudDurabilityNumbers ? 28 : 0;
            width = Math.max(barWidth, icon + numberWidth + (numberWidth > 0 ? 4 : 0));
            height = count * (Math.max(icon, textHeight) + barHeight + VisualSettings.armorHudVerticalSpacing)
                    - VisualSettings.armorHudVerticalSpacing;
        } else {
            int cellWidth = Math.max(icon, barWidth);
            width = count * cellWidth + Math.max(0, count - 1) * VisualSettings.armorHudSpacing;
            height = icon + barHeight + (textHeight > 0 ? textHeight + 3 : 0);
        }
        width = Math.max(1, width);
        height = Math.max(1, height);
        float scale = VisualSettings.armorHudScale;
        int renderWidth = Math.max(1, (int) Math.ceil(width * scale));
        int renderHeight = Math.max(1, (int) Math.ceil(height * scale));
        int screenWidth = client.getWindow().getGuiScaledWidth();
        int screenHeight = client.getWindow().getGuiScaledHeight();
        int desiredX = VisualSettings.armorHudX < 0
                ? (screenWidth - renderWidth) / 2 : VisualSettings.armorHudX;
        int x = Math.max(0, Math.min(desiredX, Math.max(0, screenWidth - renderWidth)));
        int y = Math.max(0, Math.min(VisualSettings.armorHudY, Math.max(0, screenHeight - renderHeight)));
        return new Bounds(x, y, width, height, renderWidth, renderHeight);
    }

    private static void render(GuiGraphics g, net.minecraft.client.DeltaTracker tickCounter) {
        renderInternal(g, Minecraft.getInstance(), false);
    }

    /** Preview is live: the currently equipped stacks and their real durability are used. */
    public static void renderEditorPreview(GuiGraphics g) {
        renderInternal(g, Minecraft.getInstance(), true);
    }

    private static void renderInternal(GuiGraphics g, Minecraft client, boolean preview) {
        if (client.player == null || (!preview
                && (!VisualSettings.hudEnabled || !VisualSettings.armorHudEnabled
                || VisualSettings.hudEditorActive || VisualSettings.viewmodelEditorActive
                || client.options.hideGui))) return;
        Bounds bounds = getBounds(client);
        if (bounds == null) return;
        collectRows(client);
        int opacity = preview ? Math.max(158, Math.round(VisualSettings.hudOpacity * 255.0f)) : 255;
        g.pose().pushMatrix();
        g.pose().translate(bounds.x(), bounds.y());
        g.pose().scale(VisualSettings.armorHudScale, VisualSettings.armorHudScale);
        if (VisualSettings.armorHudVerticalLayout) {
            renderVertical(g, client, opacity);
        } else {
            renderHorizontal(g, client, opacity);
        }
        g.pose().popMatrix();
    }

    private static void renderVertical(GuiGraphics g, Minecraft client, int opacity) {
        int numberWidth = VisualSettings.armorHudDurabilityNumbers ? 28 : 0;
        int icon = VisualSettings.armorHudIconSize;
        int barWidth = VisualSettings.armorHudBarWidth;
        int barHeight = VisualSettings.armorHudDurability ? VisualSettings.armorHudBarThickness : 0;
        int textHeight = Math.max(8, Math.round(client.font.lineHeight * VisualSettings.armorHudTextScale));
        int rowHeight = Math.max(icon, VisualSettings.armorHudDurabilityNumbers ? textHeight : 0)
                + barHeight + VisualSettings.armorHudVerticalSpacing;
        int y = 0;
        for (int i = 0; i < ROW_COUNT; i++) {
            if (!INCLUDED[i]) continue;
            ItemStack stack = STACKS[i];
            boolean damageable = isDamageable(stack);
            int iconX = VisualSettings.armorHudVerticalNumbersLeft ? numberWidth + (numberWidth > 0 ? 4 : 0) : 0;
            int totalWidth = Math.max(iconX + icon, barWidth + 4);
            drawBackground(g, 0, y, totalWidth, rowHeight, opacity);

            if (VisualSettings.armorHudShowItems) {
                if (stack.isEmpty()) drawEmptyIcon(g, iconX, y, icon, opacity);
                else drawItem(g, stack, iconX + (icon - 16) / 2, y + (icon - 16) / 2, icon);
            }
            if (VisualSettings.armorHudDurabilityNumbers) {
                String value = stack.isEmpty() || !damageable ? "—" : Integer.toString(remaining(stack));
                int textX = VisualSettings.armorHudVerticalNumbersLeft
                        ? Math.max(0, numberWidth - client.font.width(value)) : iconX + icon + 4;
                int textY = y + Math.max(0, (icon - textHeight) / 2);
                drawText(g, client, value, textX, textY, durabilityTextColor(i, stack), opacity);
            }
            if (VisualSettings.armorHudDurability && damageable) {
                int barX = iconX + (icon - barWidth) / 2;
                drawBar(g, barX, y + icon + 1, barWidth, barHeight, i, stack, opacity);
            }
            y += rowHeight;
        }
        if (includedCount() == 0) drawEmptyIcon(g, 0, 0, icon, opacity);
    }

    private static void renderHorizontal(GuiGraphics g, Minecraft client, int opacity) {
        int icon = VisualSettings.armorHudIconSize;
        int barWidth = VisualSettings.armorHudBarWidth;
        int barHeight = VisualSettings.armorHudDurability ? VisualSettings.armorHudBarThickness : 0;
        int textHeight = VisualSettings.armorHudDurabilityNumbers
                ? Math.max(8, Math.round(client.font.lineHeight * VisualSettings.armorHudTextScale)) : 0;
        int cellWidth = Math.max(icon, barWidth);
        int x = 0;
        for (int i = 0; i < ROW_COUNT; i++) {
            if (!INCLUDED[i]) continue;
            ItemStack stack = STACKS[i];
            boolean damageable = isDamageable(stack);
            int iconY = VisualSettings.armorHudDurabilityNumbers
                    && VisualSettings.armorHudHorizontalNumbersAbove ? textHeight + 2 : 0;
            int barY = iconY + icon + 1;
            if (VisualSettings.armorHudDurabilityNumbers
                    && !VisualSettings.armorHudHorizontalNumbersAbove) {
                barY += textHeight + 2;
            }
            drawBackground(g, x, 0, cellWidth, barY + barHeight + 1, opacity);
            int iconX = x + (cellWidth - icon) / 2;
            if (VisualSettings.armorHudShowItems) {
                if (stack.isEmpty()) drawEmptyIcon(g, iconX, iconY, icon, opacity);
                else drawItem(g, stack, iconX + (icon - 16) / 2, iconY + (icon - 16) / 2, icon);
            }
            if (VisualSettings.armorHudDurabilityNumbers) {
                String value = stack.isEmpty() || !damageable ? "—" : Integer.toString(remaining(stack));
                int textX = x + (cellWidth - client.font.width(value)) / 2;
                int textY = VisualSettings.armorHudHorizontalNumbersAbove
                        ? 0 : iconY + icon + 1;
                drawText(g, client, value, textX, textY,
                        durabilityTextColor(i, stack), opacity);
            }
            if (VisualSettings.armorHudDurability && damageable) {
                drawBar(g, x + (cellWidth - barWidth) / 2, barY, barWidth, barHeight, i, stack, opacity);
            }
            x += cellWidth + VisualSettings.armorHudSpacing;
        }
    }

    private static void drawItem(GuiGraphics g, ItemStack stack, int x, int y, int iconSize) {
        float ratio = iconSize / 16.0f;
        g.pose().pushMatrix();
        g.pose().translate(x, y);
        g.pose().scale(ratio, ratio);
        g.renderItem(stack, 0, 0);
        g.pose().popMatrix();
    }

    private static void drawEmptyIcon(GuiGraphics g, int x, int y, int icon, int opacity) {
        int alpha = Math.max(30, Math.min(105, opacity / 3));
        int color = (alpha << 24) | 0x005F7185;
        g.fill(x + icon / 2 - 3, y + icon / 2 - 1, x + icon / 2 + 3, y + icon / 2 + 1, color);
    }

    private static void drawBackground(GuiGraphics g, int x, int y, int width, int height, int opacity) {
        if (!VisualSettings.armorHudBackground) return;
        int color = VisualSettings.armorHudBackgroundColor;
        int alpha = Math.round(((color >>> 24) & 255) * (opacity / 255.0f));
        g.fill(x - 2, y - 1, x + width + 2, y + height,
                (alpha << 24) | (color & 0x00FFFFFF));
    }

    private static void drawText(GuiGraphics g, Minecraft client, String value, int x, int y,
                                 int color, int opacity) {
        g.pose().pushMatrix();
        g.pose().translate(x, y);
        g.pose().scale(VisualSettings.armorHudTextScale, VisualSettings.armorHudTextScale);
        g.drawString(client.font, value, 0, 0, withAlpha(color, opacity), true);
        g.pose().popMatrix();
    }

    private static void drawBar(GuiGraphics g, int x, int y, int width, int height,
                                int row, ItemStack stack, int opacity) {
        if (height <= 0 || width <= 0) return;
        float target = fraction(stack);
        float smooth = SMOOTHED[row];
        if (smooth < 0.0f) smooth = target;
        smooth += (target - smooth) * 0.28f;
        SMOOTHED[row] = smooth;
        if (VisualSettings.armorHudBarTrack) {
            int trackAlpha = Math.round(opacity * VisualSettings.armorHudBackgroundOpacity);
            g.fill(x, y, x + width, y + height, withAlpha(0xFF111923, trackAlpha));
        }
        int fillWidth = Math.max(0, Math.min(width, Math.round(width * smooth)));
        if (fillWidth > 0) {
            g.fill(x, y, x + fillWidth, y + height,
                    withAlpha(colorForFraction(smooth), opacity));
        }
    }

    private static boolean isDamageable(ItemStack stack) {
        return stack != null && !stack.isEmpty() && stack.isDamageableItem() && stack.getMaxDamage() > 0;
    }

    private static int remaining(ItemStack stack) {
        return Math.max(0, stack.getMaxDamage() - stack.getDamageValue());
    }

    private static float fraction(ItemStack stack) {
        return isDamageable(stack) ? Math.max(0.0f,
                Math.min(1.0f, remaining(stack) / (float) stack.getMaxDamage())) : 1.0f;
    }

    private static int durabilityTextColor(int row, ItemStack stack) {
        if (!isDamageable(stack)) return VisualSettings.armorHudTextColor;
        return colorForFraction(fraction(stack));
    }

    private static int colorForFraction(float fraction) {
        if (VisualSettings.armorHudLowWarnings && fraction <= 0.12f) return 0xFFFF3F45;
        if (!VisualSettings.armorHudAutoColors) return VisualSettings.armorHudDurabilityColor;
        if (fraction <= 0.25f) return blend(0xFFFF5555, 0xFFFF963E, fraction / 0.25f);
        if (fraction <= 0.50f) return blend(0xFFFF963E, 0xFFFFD45A, (fraction - 0.25f) / 0.25f);
        return blend(0xFFFFD45A, 0xFF59D98A, (fraction - 0.50f) / 0.50f);
    }

    private static int blend(int a, int b, float t) {
        float amount = Math.max(0.0f, Math.min(1.0f, t));
        int r = Math.round(((a >>> 16) & 255) * (1 - amount) + ((b >>> 16) & 255) * amount);
        int green = Math.round(((a >>> 8) & 255) * (1 - amount) + ((b >>> 8) & 255) * amount);
        int blue = Math.round((a & 255) * (1 - amount) + (b & 255) * amount);
        return 0xFF000000 | (r << 16) | (green << 8) | blue;
    }

    private static int withAlpha(int color, int alpha) {
        return (Math.max(0, Math.min(255, alpha)) << 24) | (color & 0x00FFFFFF);
    }
}
