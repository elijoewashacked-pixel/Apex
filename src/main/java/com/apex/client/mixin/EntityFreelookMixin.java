package com.apex.client.mixin;

import com.apex.client.ApexFreeLook;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Entity.class)
public abstract class EntityFreelookMixin {
    @Inject(method = "turn(DD)V", at = @At("HEAD"), cancellable = true)
    private void apex$keepPlayerRotation(double deltaYaw, double deltaPitch, CallbackInfo ci) {
        if (ApexFreeLook.captureTurn((Entity) (Object) this, deltaYaw, deltaPitch)) {
            ci.cancel();
        }
    }
}
