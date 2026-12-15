package com.apex.client.mixin;

import com.apex.client.ApexClient;
import com.apex.client.module.ModuleRegistry;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Removes the actual input slowdown applied by item-use effects, rather than faking momentum. */
@Mixin(LocalPlayer.class)
public abstract class LocalPlayerMixin {
    /** Keep the real player stationary while only the client camera is moved. */
    @Inject(method = "move", at = @At("HEAD"), cancellable = true)
    private void apex$freezePlayerDuringFreecam(MoverType movementType, Vec3 movement, CallbackInfo ci) {
        if (ApexClient.isFreecamActive()) {
            ((LocalPlayer) (Object) this).setDeltaMovement(Vec3.ZERO);
            ci.cancel();
        }
    }

    @Redirect(
            method = "modifyInput",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/player/LocalPlayer;itemUseSpeedMultiplier()F"
            )
    )
    private float apex$removeItemUseMovementPenalty(LocalPlayer player) {
        if (ApexClient.isEnabled("NoSlow")) {
            return Math.max(0.0f, Math.min(1.5f, ModuleRegistry.noSlowMultiplier));
        }
        return ((LocalPlayerAccessor) player).apex$invokeItemUseSpeedMultiplier();
    }

    @Inject(method = "isSlowDueToUsingItem", at = @At("HEAD"), cancellable = true)
    private void apex$allowSprintingWhileUsingItem(CallbackInfoReturnable<Boolean> cir) {
        if (ApexClient.isEnabled("NoSlow")) cir.setReturnValue(false);
    }
}
