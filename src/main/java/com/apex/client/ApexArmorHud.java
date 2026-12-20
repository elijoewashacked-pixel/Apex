package com.apex.client;

import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;

/**
 * Editable equipment HUD. Coordinates are in scaled GUI pixels; a negative X keeps it centered.
 * Rendering uses Minecraft's item renderer so it remains backend-neutral.
 */
public final class ApexArmorHud {
    private static final EquipmentSlot[] SLOTS = {
            EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET
    };
    private static final int SLOT_SIZE = 20;
    private static final int HUD_HEIGHT = 29;

    public record Bounds(int x, int y, int width, int height,
                         int renderWidth, int renderHeight) {}

    private ApexArmorHud() {}

    public static void register() {
        HudElementRegistry.addLast(
                Identifier.fromNamespaceAndPath("apex", "armor_hud"),
                ApexArmorHud::render
        );
    }

    public static Bounds getBounds(Minecraft client) {
        if (client == null || client.player == null) return null;
        int gap = VisualSettings.armorHudSpacing;
        int width = SLOTS.length * SLOT_SIZE + (SLOTS.length - 1) * gap;
        float scale = VisualSettings.armorHudScale;
        int renderWidth = Math.max(1, (int) Math.ceil(width * scale));
        int renderHeight = Math.max(1, (int) Math.ceil(HUD_HEIGHT * scale));
        int screenWidth = client.getWindow().getGuiScaledWidth();
        int screenHeight = client.getWindow().getGuiScaledHeight();
        int desiredX = VisualSettings.armorHudX < 0
                ? (screenWidth - renderWidth) / 2 : VisualSettings.armorHudX;
        int x = Math.max(0, Math.min(desiredX, Math.max(0, screenWidth - renderWidth)));
        int y = Math.max(0, Math.min(VisualSettings.armorHudY,
                Math.max(0, screenHeight - renderHeight)));
        return new Bounds(x, y, width, SLOT_SIZE, renderWidth, renderHeight);
    }

    private static void render(GuiGraphics graphics, net.minecraft.client.DeltaTracker tickCounter) {
        renderInternal(graphics, Minecraft.getInstance(), false);
    }

    /** Shows a live editor preview even when the armor HUD or master HUD is disabled. */
    public static void renderEditorPreview(GuiGraphics graphics) {
        renderInternal(graphics, Minecraft.getInstance(), true);
    }

    private static void renderInternal(GuiGraphics graphics, Minecraft client, boolean editorPreview) {
        if (client.player == null || (!editorPreview
                && (!VisualSettings.hudEnabled || !VisualSettings.armorHudEnabled
                || VisualSettings.hudEditorActive || VisualSettings.viewmodelEditorActive
                || client.options.hideGui))) {
            return;
        }

        Bounds bounds = getBounds(client);
        if (bounds == null) return;
        float scale = VisualSettings.armorHudScale;
        int gap = VisualSettings.armorHudSpacing;
        int backgroundAlpha = Math.round(255.0f * VisualSettings.armorHudBackgroundOpacity);
        int emptyAlpha = editorPreview ? 145 : 85;

        graphics.pose().pushMatrix();
        graphics.pose().translate(bounds.x(), bounds.y());
        graphics.pose().scale(scale, scale);

        for (int i = 0; i < SLOTS.length; i++) {
            int x = i * (SLOT_SIZE + gap);
            ItemStack stack = client.player.getItemBySlot(SLOTS[i]);

            if (VisualSettings.armorHudBackground) {
                int alpha = Math.max(0, Math.min(255, backgroundAlpha));
                graphics.fill(x, 0, x + SLOT_SIZE, SLOT_SIZE,
                        (alpha << 24) | 0x00101724);
                graphics.fill(x, 0, x + SLOT_SIZE, 1,
                        ((alpha * 65 / 255) << 24) | 0x005F7894);
                graphics.fill(x, SLOT_SIZE - 1, x + SLOT_SIZE, SLOT_SIZE,
                        ((alpha * 54 / 255) << 24) | 0x003B4A5D);
            }

            if (stack.isEmpty()) {
                int marker = (emptyAlpha << 24) | 0x007F91A5;
                graphics.fill(x + 7, 9, x + 13, 11, marker);
                continue;
            }

            graphics.renderItem(stack, x + 2, 2);

            if (stack.isDamageableItem() && stack.getMaxDamage() > 0) {
                float remaining = 1.0f - stack.getDamageValue() / (float) stack.getMaxDamage();
                remaining = Math.max(0.0f, Math.min(1.0f, remaining));
                int durabilityColor = remaining <= 0.10f ? 0xFFFF6262
                        : remaining <= 0.50f ? 0xFFFFC857 : 0xFF55D98A;

                if (VisualSettings.armorHudDurability) {
                    int barWidth = Math.round(14.0f * remaining);
                    graphics.fill(x + 3, 17, x + 17, 19, 0xD9000000);
                    if (barWidth > 0) {
                        graphics.fill(x + 3, 17, x + 3 + barWidth, 19, durabilityColor);
                    }
                }

                if (VisualSettings.armorHudDurabilityNumbers) {
                    String percentage = Math.round(remaining * 100.0f) + "%";
                    int textX = x + (SLOT_SIZE - client.font.width(percentage)) / 2;
                    graphics.drawString(client.font, percentage, textX, 21, durabilityColor, true);
                }
            }
        }

        graphics.pose().popMatrix();
    }
}
