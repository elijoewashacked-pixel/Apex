package com.apex.client.mixin;

import com.apex.client.ApexHud;
import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;
import com.mojang.blaze3d.platform.Window;
import net.minecraft.client.input.MouseButtonInfo;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Mouse bridge for the in-world HUD editor. */
@Mixin(MouseHandler.class)
public abstract class MouseHandlerMixin {
    @Shadow
    public abstract double getScaledXPos(Window window);

    @Shadow
    public abstract double getScaledYPos(Window window);

    @Inject(method = "onButton", at = @At("HEAD"), cancellable = true)
    private void apex$handleHudEditClick(long window, MouseButtonInfo buttonInfo,
                                         int action, CallbackInfo ci) {
        Minecraft client = Minecraft.getInstance();
        boolean consumed = ApexHud.handleMouseButton(
                buttonInfo.button(), action,
                getScaledXPos(client.getWindow()), getScaledYPos(client.getWindow()));
        if (consumed) ci.cancel();
    }

    @Inject(method = "onMove", at = @At("TAIL"))
    private void apex$updateHudDrag(long window, double rawX, double rawY, CallbackInfo ci) {
        Minecraft client = Minecraft.getInstance();
        ApexHud.handleMouseMove(
                getScaledXPos(client.getWindow()), getScaledYPos(client.getWindow()));
    }
}
