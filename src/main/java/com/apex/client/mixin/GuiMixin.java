package com.apex.client.mixin;

import com.apex.client.VisualSettings;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphics;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Suppresses the vanilla crosshair only while Apex's optional reticle is enabled. */
@Mixin(Gui.class)
public abstract class GuiMixin {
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

    @Inject(method = "renderCrosshair", at = @At("HEAD"), cancellable = true)
    private void apex$replaceVanillaCrosshair(GuiGraphics graphics, DeltaTracker tickCounter,
                                               CallbackInfo ci) {
        if (VisualSettings.customCrosshairEnabled || VisualSettings.viewmodelEditorActive) {
            ci.cancel();
        }
    }
}
