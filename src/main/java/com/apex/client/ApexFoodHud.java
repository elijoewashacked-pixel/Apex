package com.apex.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.Identifier;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.food.FoodData;
import net.minecraft.world.item.ItemStack;

/**
 * Resource-pack-aware food previews layered over Minecraft's own hunger bar.
 *
 * Sprite identifiers deliberately match vanilla's GUI food sprites. Resource packs
 * that replace the hunger bar therefore also replace the silhouettes used by previews.
 */
public final class ApexFoodHud {
    private static final Identifier FOOD_FULL =
            Identifier.fromNamespaceAndPath("minecraft", "hud/food_full");
    private static final Identifier FOOD_HALF =
            Identifier.fromNamespaceAndPath("minecraft", "hud/food_half");
    private static final Identifier FOOD_FULL_HUNGER =
            Identifier.fromNamespaceAndPath("minecraft", "hud/food_full_hunger");
    private static final Identifier FOOD_HALF_HUNGER =
            Identifier.fromNamespaceAndPath("minecraft", "hud/food_half_hunger");
    private static final int FOOD_SLOTS = 10;
    private static final int SPRITE_SIZE = 9;
    private static final int SPRITE_STEP = 8;

    private ApexFoodHud() {}

    public static void renderPreview(GuiGraphics graphics, Player player, int top, int right) {
        Minecraft client = Minecraft.getInstance();
        if (!VisualSettings.foodHudEnabled || player == null || player != client.player
                || client.options.hideGui) return;

        FoodData foodData = player.getFoodData();
        int foodLevel = clamp(foodData.getFoodLevel(), 0, 20);
        float currentSaturation = Math.max(0.0f, Math.min(20.0f, foodData.getSaturationLevel()));
        boolean hungerEffect = player.hasEffect(MobEffects.HUNGER);

        // Show the saturation already stored in the hunger bar.
        if (VisualSettings.foodHudShowSaturation) {
            drawSaturation(graphics, top, right, currentSaturation, hungerEffect);
        }

        // Read the active item component instead of maintaining a vanilla-only food list.
        if (VisualSettings.foodHudShowFoodPreview) {
            ItemStack held = player.getMainHandItem();
            FoodProperties properties = held.get(DataComponents.FOOD);
            if (properties != null && (foodLevel < 20 || properties.canAlwaysEat())) {
                int restoredFood = Math.min(20, foodLevel + Math.max(0, properties.nutrition()));
                drawFoodRestoration(graphics, top, right, foodLevel, restoredFood, hungerEffect);

                // AppleSkin-style forecast: project the food's saturation onto the restored bar.
                if (VisualSettings.foodHudShowSaturation) {
                    float projectedSaturation = Math.min(restoredFood,
                            currentSaturation + Math.max(0.0f, properties.saturation()));
                    drawSaturationDelta(graphics, top, right, currentSaturation,
                            projectedSaturation, hungerEffect);
                }
            }
        }
    }

    private static void drawSaturation(GuiGraphics graphics, int top, int right,
                                       float saturation, boolean hungerEffect) {
        float remaining = Math.max(0.0f, Math.min(20.0f, saturation));
        if (remaining <= 0.0f) return;

        Identifier full = hungerEffect ? FOOD_FULL_HUNGER : FOOD_FULL;
        Identifier half = hungerEffect ? FOOD_HALF_HUNGER : FOOD_HALF;
        for (int slot = 0; slot < FOOD_SLOTS && remaining > 0.0f; slot++) {
            float amount = Math.min(2.0f, remaining);
            Identifier sprite = amount >= 1.999f ? full : half;
            int x = right - SPRITE_SIZE - slot * SPRITE_STEP;
            drawTintedSprite(graphics, sprite, x, top, 0.34f);
            remaining -= amount;
        }
    }

    private static void drawSaturationDelta(GuiGraphics graphics, int top, int right,
                                            float currentSaturation, float projectedSaturation,
                                            boolean hungerEffect) {
        Identifier full = hungerEffect ? FOOD_FULL_HUNGER : FOOD_FULL;
        Identifier half = hungerEffect ? FOOD_HALF_HUNGER : FOOD_HALF;
        float beforeValue = Math.max(0.0f, Math.min(20.0f, currentSaturation));
        float afterValue = Math.max(beforeValue, Math.min(20.0f, projectedSaturation));

        for (int slot = 0; slot < FOOD_SLOTS; slot++) {
            float slotStart = slot * 2.0f;
            float before = Math.max(0.0f, Math.min(2.0f, beforeValue - slotStart));
            float after = Math.max(0.0f, Math.min(2.0f, afterValue - slotStart));
            if (after <= before) continue;

            int x = right - SPRITE_SIZE - slot * SPRITE_STEP;
            Identifier sprite = after >= 1.999f ? full : half;
            drawTintedSprite(graphics, sprite, x, top, 0.56f);
        }
    }

    private static void drawFoodRestoration(GuiGraphics graphics, int top, int right,
                                            int currentFood, int restoredFood,
                                            boolean hungerEffect) {
        Identifier full = hungerEffect ? FOOD_FULL_HUNGER : FOOD_FULL;
        Identifier half = hungerEffect ? FOOD_HALF_HUNGER : FOOD_HALF;
        for (int slot = 0; slot < FOOD_SLOTS; slot++) {
            int slotStart = slot * 2;
            int before = clamp(currentFood - slotStart, 0, 2);
            int after = clamp(restoredFood - slotStart, 0, 2);
            if (after <= before) continue;

            int x = right - SPRITE_SIZE - slot * SPRITE_STEP;
            Identifier sprite = after == 2 ? full : half;
            drawTintedSprite(graphics, sprite, x, top, 0.78f);
        }
    }

    private static void drawTintedSprite(GuiGraphics graphics, Identifier sprite,
                                         int x, int y, float opacity) {
        int alpha = Math.round(Math.max(0.0f, Math.min(1.0f, opacity)) * 255.0f);
        int tint = (alpha << 24) | (VisualSettings.foodHudColor & 0x00FFFFFF);
        graphics.blitSprite(RenderPipelines.GUI_TEXTURED, sprite,
                x, y, SPRITE_SIZE, SPRITE_SIZE, tint);
    }

    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }
}
