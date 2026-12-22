package com.apex.client.mixin;

import com.apex.client.ApexFreeLook;
import com.apex.client.ApexFreecam;
import com.apex.client.ApexCinematicCamera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Camera;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Supplies Apex's independent yaw/pitch to the camera setup calculation.
 * Redirecting the view angles before Camera computes its third-person offset
 * makes the camera orbit the player instead of merely rotating in place.
 */
@Mixin(Camera.class)
public abstract class CameraFreelookMixin {
    @Shadow protected abstract void setPosition(Vec3 position);
    @Shadow protected abstract void setRotation(float yaw, float pitch);

    @Inject(method = "setup", at = @At("TAIL"))
    private void apex$applyFreecamPose(Level level, Entity entity, boolean detached,
                                       boolean mirrored, float partialTick, CallbackInfo ci) {
        if (ApexFreecam.isActive() && !ApexCinematicCamera.isPlaybackActive()) {
            setPosition(ApexFreecam.cameraPosition(partialTick));
            setRotation(ApexFreecam.cameraYaw(), ApexFreecam.cameraPitch());
        }
    }

    @Redirect(
            method = "setup",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/world/entity/Entity;getViewYRot(F)F"
            )
    )
    private float apex$useFreelookYaw(Entity entity, float partialTick) {
        float fallback = entity.getViewYRot(partialTick);
        float cinematic = ApexCinematicCamera.cameraYaw(entity, partialTick, fallback);
        if (ApexCinematicCamera.isPlaybackActive()) return cinematic;
        if (ApexFreecam.isActive()) return ApexFreecam.cameraYaw();
        return ApexFreeLook.isActive() && entity == Minecraft.getInstance().player
                ? ApexFreeLook.cameraYaw() : cinematic;
    }

    @Redirect(
            method = "setup",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/world/entity/Entity;getViewXRot(F)F"
            )
    )
    private float apex$useFreelookPitch(Entity entity, float partialTick) {
        float fallback = entity.getViewXRot(partialTick);
        float cinematic = ApexCinematicCamera.cameraPitch(entity, partialTick, fallback);
        if (ApexCinematicCamera.isPlaybackActive()) return cinematic;
        if (ApexFreecam.isActive()) return ApexFreecam.cameraPitch();
        return ApexFreeLook.isActive() && entity == Minecraft.getInstance().player
                ? ApexFreeLook.cameraPitch() : cinematic;
    }
}
