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
    @Inject(method = "renderCrosshair", at = @At("HEAD"), cancellable = true)
    private void apex$replaceVanillaCrosshair(GuiGraphics graphics, DeltaTracker tickCounter,
                                               CallbackInfo ci) {
        if (VisualSettings.customCrosshairEnabled || VisualSettings.viewmodelEditorActive) {
            ci.cancel();
        }
    }
}
