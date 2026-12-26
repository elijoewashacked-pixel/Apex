package com.apex.client.mixin;

import com.apex.client.VisualSettings;
import com.apex.client.ApexFoodHud;
import com.apex.client.HudElementId;
import com.apex.client.rehearse.ApexRehearse;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Suppresses the vanilla crosshair only while Apex's optional reticle is enabled. */
@Mixin(Gui.class)
public abstract class GuiMixin {
    @Unique
    private boolean apex$scoreboardMatrixPushed;
    /**
     * Hide Minecraft's 2D HUD while the live viewmodel editor is open.
     * This runs in Gui.render, after GameRenderer has already drawn the first-person
     * hand/item, so it does not suppress the viewmodel itself.
     */
    @Inject(method = "render", at = @At("HEAD"), cancellable = true)
    private void apex$hideVanillaHudForViewmodelEditor(GuiGraphics graphics,
                                                       DeltaTracker tickCounter,
                                                       CallbackInfo ci) {
        if (VisualSettings.viewmodelEditorActive) {
            ci.cancel();
        }
    }

    /**
     * Replace the vanilla status-effect overlay only while Apex's own Potion Effects
     * widget is enabled. When the widget or master HUD is disabled, vanilla rendering
     * remains untouched.
     */
    @Inject(method = "render", at = @At("TAIL"))
    private void apex$renderRehearseNotice(GuiGraphics graphics, DeltaTracker tickCounter,
                                           CallbackInfo ci) {
        if (Minecraft.getInstance().screen == null) {
            ApexRehearse.renderAvailabilityToast(graphics);
        }
    }

    @Inject(method = "renderEffects", at = @At("HEAD"), cancellable = true)
    private void apex$hideVanillaPotionEffects(GuiGraphics graphics,
                                                DeltaTracker tickCounter,
                                                CallbackInfo ci) {
        if (VisualSettings.hudEnabled
                && VisualSettings.hudElement(HudElementId.POTION_EFFECTS).enabled) {
            ci.cancel();
        }
    }

    @Inject(method = "renderCrosshair", at = @At("HEAD"), cancellable = true)
    private void apex$replaceVanillaCrosshair(GuiGraphics graphics, DeltaTracker tickCounter,
                                               CallbackInfo ci) {
        if (VisualSettings.customCrosshairEnabled || VisualSettings.viewmodelEditorActive) {
            ci.cancel();
        }
    }

    @Inject(method = "renderScoreboardSidebar", at = @At("HEAD"), cancellable = true)
    private void apex$scaleVanillaScoreboard(GuiGraphics graphics, DeltaTracker tickCounter,
                                             CallbackInfo ci) {
        apex$scoreboardMatrixPushed = false;
        if (!VisualSettings.scoreboardEnabled) {
            ci.cancel();
            return;
        }
        float scale = VisualSettings.scoreboardScale;
        if (Math.abs(scale - 1.0f) < 0.001f
                && VisualSettings.scoreboardX == 0 && VisualSettings.scoreboardY == 0) return;

        float screenWidth = Minecraft.getInstance().getWindow().getGuiScaledWidth();
        graphics.pose().pushMatrix();
        graphics.pose().translate(screenWidth * (1.0f - scale) + VisualSettings.scoreboardX,
                VisualSettings.scoreboardY);
        graphics.pose().scale(scale, scale);
        apex$scoreboardMatrixPushed = true;
    }

    @Inject(method = "renderScoreboardSidebar", at = @At("RETURN"))
    private void apex$restoreScoreboardMatrix(GuiGraphics graphics, DeltaTracker tickCounter,
                                              CallbackInfo ci) {
        if (apex$scoreboardMatrixPushed) {
            graphics.pose().popMatrix();
            apex$scoreboardMatrixPushed = false;
        }
    }

    /**
     * Draw the saturation halo first; vanilla then renders its normal food sprites
     * on top, preserving every pixel of the food bar itself.
     */
    @Inject(method = "renderFood", at = @At("HEAD"))
    private void apex$renderSaturationHalo(GuiGraphics graphics, Player player,
                                           int top, int right, CallbackInfo ci) {
        ApexFoodHud.renderSaturationOutline(graphics, player, top, right);
    }

    /**
     * Render held-food restoration previews after vanilla has drawn the hunger bar.
     * The preview reuses Minecraft's GUI food sprites, so resource packs remain in control.
     */
    @Inject(method = "renderFood", at = @At("TAIL"))
    private void apex$renderFoodPreviews(GuiGraphics graphics, Player player,
                                         int top, int right, CallbackInfo ci) {
        ApexFoodHud.renderPreview(graphics, player, top, right);
    }
}
