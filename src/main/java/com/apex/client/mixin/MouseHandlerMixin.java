package com.apex.client.mixin;

import com.apex.client.ApexHud;
import com.apex.client.ApexFreeLook;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.Minecraft;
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

    @Inject(method = "turnPlayer", at = @At("TAIL"))
    private void apex$trackMouseLook(double movementTime, CallbackInfo ci) {
        Minecraft client = Minecraft.getInstance();
        if (client.player == null) {
            ApexHud.recordMouseLook(0.0f, 0.0f);
            return;
        }
        float yaw = ApexFreeLook.isActive() ? ApexFreeLook.cameraYaw() : client.player.getYRot();
        float pitch = ApexFreeLook.isActive() ? ApexFreeLook.cameraPitch() : client.player.getXRot();
        ApexHud.recordMouseLook(yaw, pitch);
    }
}
