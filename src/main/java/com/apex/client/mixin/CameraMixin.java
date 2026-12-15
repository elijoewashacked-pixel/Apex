package com.apex.client.mixin;

import com.apex.client.ApexClient;
import net.minecraft.client.Camera;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Applies the separately controlled Freecam position after vanilla camera setup. */
@Mixin(Camera.class)
public abstract class CameraMixin {
    @Shadow
    protected abstract void setPosition(double x, double y, double z);

    @Shadow
    protected abstract void setRotation(float yaw, float pitch);

    @Inject(method = "setup", at = @At("TAIL"))
    private void apex$applyFreecam(Level level, Entity focusedEntity, boolean thirdPerson,
                                   boolean inverseView, float partialTick, CallbackInfo ci) {
        if (!ApexClient.isFreecamActive()) return;
        Vec3 position = ApexClient.getFreecamPosition();
        setPosition(position.x, position.y, position.z);
        setRotation(ApexClient.getFreecamYaw(), ApexClient.getFreecamPitch());
    }
}
