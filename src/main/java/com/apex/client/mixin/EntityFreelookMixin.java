package com.apex.client.mixin;

import com.apex.client.ApexFreeLook;
import com.apex.client.ApexFreecam;
import com.apex.client.ApexCinematicCamera;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Entity.class)
public abstract class EntityFreelookMixin {
    @Inject(method = "turn(DD)V", at = @At("HEAD"), cancellable = true)
    private void apex$keepPlayerRotation(double deltaYaw, double deltaPitch, CallbackInfo ci) {
        Entity entity = (Entity) (Object) this;
        if (ApexCinematicCamera.isPlaybackActive() && entity == Minecraft.getInstance().player) {
            ci.cancel();
            return;
        }
        if (ApexFreecam.captureTurn(entity, deltaYaw, deltaPitch)) { ci.cancel(); return; }
        if (ApexFreeLook.captureTurn(entity, deltaYaw, deltaPitch)) {
            ci.cancel();
        }
    }
}
