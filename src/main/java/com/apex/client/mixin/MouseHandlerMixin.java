package com.apex.client.mixin;

import com.apex.client.ApexHud;
import com.apex.client.ApexFreeLook;
import com.apex.client.ApexFreecam;
import com.apex.client.ApexZoom;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.Minecraft;
import net.minecraft.client.input.MouseButtonInfo;
import org.lwjgl.glfw.GLFW;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArgs;
import org.spongepowered.asm.mixin.injection.invoke.arg.Args;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Records real gameplay mouse presses for the editable CPS HUD. */
@Mixin(MouseHandler.class)
public abstract class MouseHandlerMixin {
    @ModifyArgs(
            method = "turnPlayer",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/client/player/LocalPlayer;turn(DD)V")
    )
    private void apex$reduceMouseSensitivityWhileZoomed(Args args) {
        double multiplier = ApexZoom.mouseSensitivityScale();
        if (multiplier >= 0.9999) return;
        args.set(0, (double) args.get(0) * multiplier);
        args.set(1, (double) args.get(1) * multiplier);
    }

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
        float yaw = ApexFreecam.isActive() ? ApexFreecam.cameraYaw()
                : ApexFreeLook.isActive() ? ApexFreeLook.cameraYaw() : client.player.getYRot();
        float pitch = ApexFreecam.isActive() ? ApexFreecam.cameraPitch()
                : ApexFreeLook.isActive() ? ApexFreeLook.cameraPitch() : client.player.getXRot();
        ApexHud.recordMouseLook(yaw, pitch);
    }
}
