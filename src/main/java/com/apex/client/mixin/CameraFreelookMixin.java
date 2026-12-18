package com.apex.client.mixin;

import com.apex.client.ApexFreeLook;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Camera;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Supplies Apex's independent yaw/pitch to the camera setup calculation.
 * Redirecting the view angles before Camera computes its third-person offset
 * makes the camera orbit the player instead of merely rotating in place.
 */
@Mixin(Camera.class)
public abstract class CameraFreelookMixin {
    @Redirect(
            method = "setup",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/world/entity/Entity;getViewYRot(F)F"
            )
    )
    private float apex$useFreelookYaw(Entity entity, float partialTick) {
        if (ApexFreeLook.isActive() && entity == Minecraft.getInstance().player) {
            return ApexFreeLook.cameraYaw();
        }
        return entity.getViewYRot(partialTick);
    }

    @Redirect(
            method = "setup",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/world/entity/Entity;getViewXRot(F)F"
            )
    )
    private float apex$useFreelookPitch(Entity entity, float partialTick) {
        if (ApexFreeLook.isActive() && entity == Minecraft.getInstance().player) {
            return ApexFreeLook.cameraPitch();
        }
        return entity.getViewXRot(partialTick);
    }
}
