package com.apex.client;

import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.resources.Identifier;

/**
 * Lightweight equipment HUD. Draws the four worn armor pieces and their remaining durability
 * using Minecraft's GUI item renderer, so it follows the active rendering backend.
 */
public final class ApexArmorHud {
    private static final EquipmentSlot[] SLOTS = {
            EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET
    };
    private static final int SLOT_SIZE = 20;
    private static final int SLOT_GAP = 2;

    private ApexArmorHud() {}

    public static void register() {
        HudElementRegistry.addLast(
                Identifier.fromNamespaceAndPath("apex", "armor_hud"),
                ApexArmorHud::render
        );
    }

    private static void render(GuiGraphics graphics, net.minecraft.client.DeltaTracker tickCounter) {
        Minecraft client = Minecraft.getInstance();
        if (!VisualSettings.hudEnabled || !VisualSettings.armorHudEnabled
                || VisualSettings.hudEditorActive || VisualSettings.viewmodelEditorActive
                || client.player == null || client.options.hideGui) {
            return;
        }

        int totalWidth = SLOTS.length * SLOT_SIZE + (SLOTS.length - 1) * SLOT_GAP;
        int left = (client.getWindow().getGuiScaledWidth() - totalWidth) / 2;
        int top = 8;

        for (int i = 0; i < SLOTS.length; i++) {
            int x = left + i * (SLOT_SIZE + SLOT_GAP);
            ItemStack stack = client.player.getItemBySlot(SLOTS[i]);

            graphics.fill(x, top, x + SLOT_SIZE, top + SLOT_SIZE, 0xA9101724);
            graphics.fill(x, top, x + SLOT_SIZE, top + 1, 0x665F7894);
            graphics.fill(x, top + SLOT_SIZE - 1, x + SLOT_SIZE, top + SLOT_SIZE, 0x553B4A5D);

            if (stack.isEmpty()) {
                graphics.fill(x + 7, top + 9, x + 13, top + 11, 0x557F91A5);
                continue;
            }

            graphics.renderItem(stack, x + 2, top + 2);

            if (stack.isDamageableItem() && stack.getMaxDamage() > 0) {
                float remaining = 1.0f - stack.getDamageValue() / (float) stack.getMaxDamage();
                remaining = Math.max(0.0f, Math.min(1.0f, remaining));
                int barWidth = Math.round(14.0f * remaining);
                int color = remaining > 0.5f ? 0xFF55D98A
                        : remaining > 0.2f ? 0xFFFFC857 : 0xFFFF6262;
                graphics.fill(x + 3, top + 17, x + 17, top + 19, 0xD9000000);
                if (barWidth > 0) {
                    graphics.fill(x + 3, top + 17, x + 3 + barWidth, top + 19, color);
                }
            }
        }
    }
}
