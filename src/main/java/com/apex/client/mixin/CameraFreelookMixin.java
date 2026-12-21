package com.apex.client.mixin;

import com.apex.client.ApexFreelook;
import net.minecraft.client.Camera;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Supplies Freelook rotation to Camera.setup before Minecraft calculates its
 * detached-camera back-off and collision clipping.
 */
@Mixin(Camera.class)
public abstract class CameraFreelookMixin {
    @Redirect(
            method = "setup(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/entity/Entity;ZZF)V",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/world/entity/Entity;getViewYRot(F)F"
            )
    )
    private float apex$freelookCameraYaw(Entity entity, float partialTick) {
        return ApexFreelook.cameraYaw(entity, partialTick);
    }

    @Redirect(
            method = "setup(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/entity/Entity;ZZF)V",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/world/entity/Entity;getViewXRot(F)F"
            )
    )
    private float apex$freelookCameraPitch(Entity entity, float partialTick) {
        return ApexFreelook.cameraPitch(entity, partialTick);
    }
}
