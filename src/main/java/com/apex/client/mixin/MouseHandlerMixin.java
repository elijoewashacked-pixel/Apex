package com.apex.client.mixin;

import com.apex.client.ApexHud;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.input.MouseButtonInfo;
import org.lwjgl.glfw.GLFW;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Records real gameplay mouse presses for the editable CPS HUD. */
@Mixin(MouseHandler.class)
public abstract class MouseHandlerMixin {
    @Inject(method = "onButton", at = @At("HEAD"))
    private void apex$trackMousePress(long window, MouseButtonInfo button, int action,
                                      CallbackInfo ci) {
        if (action == GLFW.GLFW_PRESS) {
            ApexHud.recordMouseClick(button.button());
        }
    }

    @Inject(method = "onMove", at = @At("TAIL"))
    private void apex$trackMouseMovement(long window, double x, double y, CallbackInfo ci) {
        ApexHud.recordMouseMovement(x, y);
    }
}
