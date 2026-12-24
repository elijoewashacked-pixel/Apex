package com.apex.client;

import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

/** Actual equipment items with independently editable component positions and appearance. */
public final class ApexArmorHud {
    private static final int ROW_COUNT = 9;
    private static final ItemStack[] STACKS = new ItemStack[ROW_COUNT];
    private static final boolean[] INCLUDED = new boolean[ROW_COUNT];
    private static final float[] SMOOTHED = {-1, -1, -1, -1, -1, -1, -1, -1, -1};
    private static final EquipmentSlot[] ARMOR_SLOTS = {
            EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET
    };

    public record Bounds(int x, int y, int width, int height, int renderWidth, int renderHeight) {}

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

        boolean bowEquipped = isBowOrCrossbow(main) || isBowOrCrossbow(off);
        ItemStack normalArrow = bowEquipped && VisualSettings.armorHudShowArrows
                && VisualSettings.armorHudNormalArrowsEnabled
                ? findArrow(client, Items.ARROW) : ItemStack.EMPTY;
        ItemStack spectralArrow = bowEquipped && VisualSettings.armorHudShowArrows
                && VisualSettings.armorHudSpectralArrowsEnabled
                ? findArrow(client, Items.SPECTRAL_ARROW) : ItemStack.EMPTY;
        ItemStack tippedArrow = bowEquipped && VisualSettings.armorHudShowArrows
                && VisualSettings.armorHudTippedArrowsEnabled
                ? findArrow(client, Items.TIPPED_ARROW) : ItemStack.EMPTY;
        STACKS[6] = normalArrow;
        STACKS[7] = spectralArrow;
        STACKS[8] = tippedArrow;
        INCLUDED[6] = !normalArrow.isEmpty();
        INCLUDED[7] = !spectralArrow.isEmpty();
        INCLUDED[8] = !tippedArrow.isEmpty();
    }

    private static boolean isBowOrCrossbow(ItemStack stack) {
        return !stack.isEmpty() && (stack.is(Items.BOW) || stack.is(Items.CROSSBOW));
    }

    private static ItemStack findArrow(Minecraft client, Item item) {
        var inventory = client.player.getInventory();
        int limit = Math.min(36, inventory.getContainerSize());
        for (int slot = 0; slot < limit; slot++) {
            ItemStack stack = inventory.getItem(slot);
            if (!stack.isEmpty() && stack.is(item)) return stack.copy();
        }
        return ItemStack.EMPTY;
    }

    private static int includedCount() {
        int count = 0;
        for (boolean visible : INCLUDED) if (visible) count++;
        return count;
    }

    private static ArmorHudSlotSettings piece(int index) {
        return VisualSettings.armorHudPiece(ArmorHudSlotId.values()[index]);
    }

    private static int textHeight(Minecraft client, ArmorHudSlotSettings piece) {
        return VisualSettings.armorHudDurabilityNumbers && piece.showDurabilityText
                ? Math.max(8, Math.round(client.font.lineHeight * VisualSettings.armorHudTextScale)) : 0;
    }

    private static int effectiveBarWidth(ArmorHudSlotSettings piece) {
        return piece.barWidth > 0 ? piece.barWidth : VisualSettings.armorHudBarWidth;
    }

    private static int effectiveBarThickness(ArmorHudSlotSettings piece) {
        return piece.barThickness > 0 ? piece.barThickness : VisualSettings.armorHudBarThickness;
    }

    private static boolean hasBar(ArmorHudSlotSettings piece, ItemStack stack) {
        return VisualSettings.armorHudDurability && piece.showDurabilityBar && isDamageable(stack);
    }

    /** Bounds of the complete grouped layout, used as the default child layout origin. */
    private static Bounds getGroupedBounds(Minecraft client) {
        if (client == null || client.player == null) return null;
        collectRows(client);
        int count = Math.max(1, includedCount());
        int icon = VisualSettings.armorHudIconSize;
        int width;
        int height;
        if (VisualSettings.armorHudVerticalLayout) {
            int numberWidth = VisualSettings.armorHudDurabilityNumbers ? 28 : 0;
            width = Math.max(VisualSettings.armorHudBarWidth + 4,
                    icon + numberWidth + (numberWidth > 0 ? 4 : 0));
            height = count * (Math.max(icon, VisualSettings.armorHudDurabilityNumbers
                    ? Math.round(client.font.lineHeight * VisualSettings.armorHudTextScale) : 0)
                    + (VisualSettings.armorHudDurability ? VisualSettings.armorHudBarThickness : 0)
                    + VisualSettings.armorHudVerticalSpacing) - VisualSettings.armorHudVerticalSpacing;
        } else {
            int cellWidth = Math.max(icon, VisualSettings.armorHudBarWidth);
            width = count * cellWidth + Math.max(0, count - 1) * VisualSettings.armorHudSpacing;
            height = icon + (VisualSettings.armorHudDurability ? VisualSettings.armorHudBarThickness : 0)
                    + (VisualSettings.armorHudDurabilityNumbers
                    ? Math.round(client.font.lineHeight * VisualSettings.armorHudTextScale) + 3 : 0);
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

    /** Exact bounds for one item, used by the renderer and the editor's child hit-testing. */
    public static Bounds getSlotBounds(Minecraft client, ArmorHudSlotId id) {
        if (client == null || client.player == null || id == null) return null;
        collectRows(client);
        int index = id.ordinal();
        if (index < 0 || index >= ROW_COUNT || !INCLUDED[index]) return null;
        Bounds group = getGroupedBounds(client);
        if (group == null) return null;

        int order = 0;
        for (int i = 0; i < index; i++) if (INCLUDED[i]) order++;
        ArmorHudSlotSettings settings = piece(index);
        ItemStack stack = STACKS[index];
        int icon = settings.iconSize > 0 ? settings.iconSize : VisualSettings.armorHudIconSize;
        boolean showItem = VisualSettings.armorHudShowItems && settings.showItemIcon;
        int textH = textHeight(client, settings);
        int barW = hasBar(settings, stack) ? effectiveBarWidth(settings) : 0;
        int barH = hasBar(settings, stack) ? effectiveBarThickness(settings) : 0;
        int width;
        int height;
        int localX;
        int localY;
        if (VisualSettings.armorHudVerticalLayout) {
            int textW = textH > 0 ? 28 : 0;
            int iconW = showItem ? icon : 0;
            width = Math.max(barW + 4, iconW + textW + (textW > 0 && iconW > 0 ? 4 : 0));
            height = Math.max(icon, textH) + barH + VisualSettings.armorHudVerticalSpacing;
            localX = 0;
            localY = order * height;
        } else {
            int cellW = Math.max(showItem ? icon : 0, barW);
            width = Math.max(1, cellW);
            height = (showItem ? icon : 0) + barH + (textH > 0 ? textH + 3 : 0);
            localX = order * (cellW + VisualSettings.armorHudSpacing);
            localY = 0;
        }

        float scale = VisualSettings.armorHudScale * settings.scale;
        int renderWidth = Math.max(1, (int) Math.ceil(width * scale));
        int renderHeight = Math.max(1, (int) Math.ceil(height * scale));
        int screenWidth = client.getWindow().getGuiScaledWidth();
        int screenHeight = client.getWindow().getGuiScaledHeight();
        int x = group.x() + Math.round(localX * VisualSettings.armorHudScale);
        int y = group.y() + Math.round(localY * VisualSettings.armorHudScale);
        if (settings.positionConfigured) {
            HudAnchorMode h = HudAnchorLayout.resolved(settings.horizontalAnchor,
                    settings.resolvedHorizontalAnchor);
            HudAnchorMode v = HudAnchorLayout.resolved(settings.verticalAnchor,
                    settings.resolvedVerticalAnchor);
            x = (int) Math.round(HudAnchorLayout.position(settings.x, h, renderWidth, screenWidth));
            y = (int) Math.round(HudAnchorLayout.position(settings.y, v, renderHeight, screenHeight));
        }
        x = Math.max(0, Math.min(x, Math.max(0, screenWidth - renderWidth)));
        y = Math.max(0, Math.min(y, Math.max(0, screenHeight - renderHeight)));
        return new Bounds(x, y, width, height, renderWidth, renderHeight);
    }

    public static Bounds getBounds(Minecraft client) {
        if (!VisualSettings.armorHudIndependentPiecesEnabled) return getGroupedBounds(client);
        Bounds union = null;
        for (ArmorHudSlotId id : ArmorHudSlotId.values()) {
            Bounds b = getSlotBounds(client, id);
            if (b == null) continue;
            if (union == null) {
                union = b;
            } else {
                int left = Math.min(union.x(), b.x());
                int top = Math.min(union.y(), b.y());
                int right = Math.max(union.x() + union.renderWidth(), b.x() + b.renderWidth());
                int bottom = Math.max(union.y() + union.renderHeight(), b.y() + b.renderHeight());
                union = new Bounds(left, top, right - left, bottom - top, right - left, bottom - top);
            }
        }
        return union != null ? union : getGroupedBounds(client);
    }

    private static void render(GuiGraphics g, net.minecraft.client.DeltaTracker tickCounter) {
        renderInternal(g, Minecraft.getInstance(), false);
    }

    /** Preview draws actual current equipment and durability, not fake editor values. */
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
        if (VisualSettings.armorHudIndependentPiecesEnabled) {
            for (ArmorHudSlotId id : ArmorHudSlotId.values()) {
                Bounds slotBounds = getSlotBounds(client, id);
                if (slotBounds != null) renderIndependentPiece(g, client, id, slotBounds, opacity);
            }
            return;
        }
        g.pose().pushMatrix();
        g.pose().translate(bounds.x(), bounds.y());
        g.pose().scale(VisualSettings.armorHudScale, VisualSettings.armorHudScale);
        drawDawnPanel(g, 0, 0, bounds.width(), bounds.height(), opacity);
        if (VisualSettings.armorHudVerticalLayout) renderVertical(g, client, opacity);
        else renderHorizontal(g, client, opacity);
        g.pose().popMatrix();
    }

    private static void renderVertical(GuiGraphics g, Minecraft client, int opacity) {
        int icon = VisualSettings.armorHudIconSize;
        int y = 0;
        for (int i = 0; i < ROW_COUNT; i++) {
            if (!INCLUDED[i]) continue;
            ArmorHudSlotSettings settings = piece(i);
            ItemStack stack = STACKS[i];
            boolean damageable = isDamageable(stack);
            boolean showText = VisualSettings.armorHudDurabilityNumbers && settings.showDurabilityText;
            boolean showBar = VisualSettings.armorHudDurability && settings.showDurabilityBar && damageable;
            int textHeight = showText ? Math.max(8,
                    Math.round(client.font.lineHeight * VisualSettings.armorHudTextScale)) : 0;
            int textWidth = showText ? 28 : 0;
            int barWidth = showBar ? effectiveBarWidth(settings) : 0;
            int barHeight = showBar ? effectiveBarThickness(settings) : 0;
            int gap = textWidth > 0 && VisualSettings.armorHudShowItems ? 4 : 0;
            int iconX = VisualSettings.armorHudVerticalNumbersLeft ? textWidth + gap : 0;
            int width = Math.max(barWidth + 4, (VisualSettings.armorHudShowItems ? icon : 0) + textWidth + gap);
            int rowHeight = Math.max(icon, textHeight) + barHeight + VisualSettings.armorHudVerticalSpacing;
            drawBackground(g, 0, y, width, rowHeight, opacity);
            if (VisualSettings.armorHudShowItems) {
                if (stack.isEmpty()) drawEmptyIcon(g, iconX, y, icon, opacity);
                else drawItem(g, stack, iconX + (icon - 16) / 2, y + (icon - 16) / 2, icon);
            }
            if (showText) {
                String value = damageable ? Integer.toString(remaining(stack)) : "—";
                int tx = VisualSettings.armorHudVerticalNumbersLeft
                        ? Math.max(0, textWidth - client.font.width(value)) : iconX + icon + 4;
                int ty = y + Math.max(0, (icon - textHeight) / 2);
                int color = settings.textColor != 0 ? settings.textColor : durabilityTextColor(stack);
                drawText(g, client, value, tx, ty, color, opacity);
            }
            if (showBar) {
                int bx = iconX + (icon - barWidth) / 2;
                drawBar(g, bx, y + icon + 1, barWidth, barHeight, i, stack, opacity, settings);
            }
            y += rowHeight;
        }
        if (includedCount() == 0) drawEmptyIcon(g, 0, 0, icon, opacity);
    }

    private static void renderHorizontal(GuiGraphics g, Minecraft client, int opacity) {
        int icon = VisualSettings.armorHudIconSize;
        int x = 0;
        for (int i = 0; i < ROW_COUNT; i++) {
            if (!INCLUDED[i]) continue;
            ArmorHudSlotSettings settings = piece(i);
            ItemStack stack = STACKS[i];
            boolean damageable = isDamageable(stack);
            boolean showText = VisualSettings.armorHudDurabilityNumbers && settings.showDurabilityText;
            boolean showBar = VisualSettings.armorHudDurability && settings.showDurabilityBar && damageable;
            int textHeight = showText ? Math.max(8,
                    Math.round(client.font.lineHeight * VisualSettings.armorHudTextScale)) : 0;
            int barWidth = showBar ? effectiveBarWidth(settings) : 0;
            int barHeight = showBar ? effectiveBarThickness(settings) : 0;
            int cellWidth = Math.max(VisualSettings.armorHudShowItems ? icon : 0, barWidth);
            int iconY = showText && VisualSettings.armorHudHorizontalNumbersAbove ? textHeight + 2 : 0;
            int barY = iconY + (VisualSettings.armorHudShowItems ? icon : 0) + 1;
            if (showText && !VisualSettings.armorHudHorizontalNumbersAbove) barY += textHeight + 2;
            int totalHeight = barY + barHeight + 1;
            drawBackground(g, x, 0, cellWidth, totalHeight, opacity);
            int iconX = x + (cellWidth - icon) / 2;
            if (VisualSettings.armorHudShowItems) {
                if (stack.isEmpty()) drawEmptyIcon(g, iconX, iconY, icon, opacity);
                else drawItem(g, stack, iconX + (icon - 16) / 2, iconY + (icon - 16) / 2, icon);
            }
            if (showText) {
                String value = damageable ? Integer.toString(remaining(stack)) : "—";
                int tx = x + (cellWidth - client.font.width(value)) / 2;
                int ty = VisualSettings.armorHudHorizontalNumbersAbove ? 0 : iconY + icon + 1;
                int color = settings.textColor != 0 ? settings.textColor : durabilityTextColor(stack);
                drawText(g, client, value, tx, ty, color, opacity);
            }
            if (showBar) {
                drawBar(g, x + (cellWidth - barWidth) / 2, barY,
                        barWidth, barHeight, i, stack, opacity, settings);
            }
            x += cellWidth + VisualSettings.armorHudSpacing;
        }
    }

    private static void renderIndependentPiece(GuiGraphics g, Minecraft client,
                                                ArmorHudSlotId id, Bounds bounds, int opacity) {
        int index = id.ordinal();
        ArmorHudSlotSettings settings = piece(index);
        ItemStack stack = STACKS[index];
        boolean damageable = isDamageable(stack);
        boolean showText = VisualSettings.armorHudDurabilityNumbers && settings.showDurabilityText;
        boolean showBar = VisualSettings.armorHudDurability && settings.showDurabilityBar && damageable;
        int icon = settings.iconSize > 0 ? settings.iconSize : VisualSettings.armorHudIconSize;
        boolean showItem = VisualSettings.armorHudShowItems && settings.showItemIcon;
        int textHeight = showText ? Math.max(8,
                Math.round(client.font.lineHeight * VisualSettings.armorHudTextScale)) : 0;
        int barWidth = showBar ? effectiveBarWidth(settings) : 0;
        int barHeight = showBar ? effectiveBarThickness(settings) : 0;
        float scale = VisualSettings.armorHudScale * settings.scale;

        g.pose().pushMatrix();
        g.pose().translate(bounds.x(), bounds.y());
        g.pose().scale(scale, scale);
        drawDawnPanel(g, 0, 0, bounds.width(), bounds.height(), opacity);
        if (VisualSettings.armorHudVerticalLayout) {
            int textWidth = showText ? 28 : 0;
            int gap = textWidth > 0 && showItem ? 4 : 0;
            int iconX = VisualSettings.armorHudVerticalNumbersLeft ? textWidth + gap : 0;
            int width = Math.max(barWidth + 4, (showItem ? icon : 0) + textWidth + gap);
            int height = Math.max(icon, textHeight) + barHeight + VisualSettings.armorHudVerticalSpacing;
            drawBackground(g, 0, 0, width, height, opacity);
            if (showItem) {
                if (stack.isEmpty()) drawEmptyIcon(g, iconX, 0, icon, opacity);
                else drawItem(g, stack, iconX + (icon - 16) / 2, (icon - 16) / 2, icon);
            }
            if (showText) {
                String value = damageable ? Integer.toString(remaining(stack)) : "—";
                int tx = VisualSettings.armorHudVerticalNumbersLeft
                        ? Math.max(0, textWidth - client.font.width(value)) : iconX + icon + 4;
                int ty = Math.max(0, (icon - client.font.lineHeight) / 2);
                int color = settings.textColor != 0 ? settings.textColor : durabilityTextColor(stack);
                drawText(g, client, value, tx, ty, color, opacity);
            }
            if (showBar) {
                drawBar(g, iconX + (icon - barWidth) / 2, icon + 1,
                        barWidth, barHeight, index, stack, opacity, settings);
            }
        } else {
            int cellWidth = Math.max(showItem ? icon : 0, barWidth);
            int iconY = showText && VisualSettings.armorHudHorizontalNumbersAbove ? textHeight + 2 : 0;
            int barY = iconY + (showItem ? icon : 0) + 1;
            if (showText && !VisualSettings.armorHudHorizontalNumbersAbove) barY += textHeight + 2;
            int height = barY + barHeight + 1;
            drawBackground(g, 0, 0, cellWidth, height, opacity);
            int iconX = (cellWidth - icon) / 2;
            if (showItem) {
                if (stack.isEmpty()) drawEmptyIcon(g, iconX, iconY, icon, opacity);
                else drawItem(g, stack, iconX + (icon - 16) / 2, iconY + (icon - 16) / 2, icon);
            }
            if (showText) {
                String value = damageable ? Integer.toString(remaining(stack)) : "—";
                int tx = (cellWidth - client.font.width(value)) / 2;
                int ty = VisualSettings.armorHudHorizontalNumbersAbove ? 0 : iconY + icon + 1;
                int color = settings.textColor != 0 ? settings.textColor : durabilityTextColor(stack);
                drawText(g, client, value, tx, ty, color, opacity);
            }
            if (showBar) drawBar(g, (cellWidth - barWidth) / 2, barY,
                    barWidth, barHeight, index, stack, opacity, settings);
        }
        g.pose().popMatrix();
    }

    private static void drawItem(GuiGraphics g, ItemStack stack, int x, int y, int iconSize) {
        float ratio = iconSize / 16.0f;
        g.pose().pushMatrix();
        g.pose().translate(x, y);
        g.pose().scale(ratio, ratio);
        g.renderItem(stack, 0, 0);
        if (stack.getCount() > 1) {
            String count = Integer.toString(stack.getCount());
            var font = Minecraft.getInstance().font;
            g.drawString(font, count, 16 - font.width(count), 10, 0xFFFFFFFF, true);
        }
        g.pose().popMatrix();
    }

    private static void drawEmptyIcon(GuiGraphics g, int x, int y, int icon, int opacity) {
        int alpha = Math.max(30, Math.min(105, opacity / 3));
        int color = (alpha << 24) | 0x005F7185;
        g.fill(x + icon / 2 - 3, y + icon / 2 - 1, x + icon / 2 + 3, y + icon / 2 + 1, color);
    }

    private static void drawDawnPanel(GuiGraphics g, int x, int y, int width, int height, int opacity) {
        // Dawn controls the panel's finish, but the explicit armor-background toggle
        // remains authoritative. Never draw a fallback card while the background is off.
        if (!VisualSettings.dawnHudStyleEnabled || !VisualSettings.armorHudBackground) return;
        int background = VisualSettings.armorHudBackgroundColor;
        int backgroundAlpha = Math.round(((background >>> 24) & 255) * (opacity / 255.0f));
        int borderAlpha = Math.round(opacity * 0.30f);
        if (backgroundAlpha <= 0) return;
        com.apex.client.gui.ApexEditorComponents.drawRounded(g,
                x - 3, y - 2, x + width + 3, y + height + 2, 5,
                withAlpha(0xFF9AA7B6, borderAlpha));
        com.apex.client.gui.ApexEditorComponents.drawRounded(g,
                x - 2, y - 1, x + width + 2, y + height + 1, 4,
                (backgroundAlpha << 24) | (background & 0x00FFFFFF));
    }

    private static void drawBackground(GuiGraphics g, int x, int y, int width, int height, int opacity) {
        // In Dawn mode the grouped/individual panel is drawn once around the complete widget.
        if (VisualSettings.dawnHudStyleEnabled || !VisualSettings.armorHudBackground) return;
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
                                int row, ItemStack stack, int opacity, ArmorHudSlotSettings settings) {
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
            int color = settings.barColor != 0 ? settings.barColor : colorForFraction(smooth);
            g.fill(x, y, x + fillWidth, y + height, withAlpha(color, opacity));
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

    private static int durabilityTextColor(ItemStack stack) {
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
