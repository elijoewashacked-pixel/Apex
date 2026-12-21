package com.apex.client.mixin;

import com.apex.client.ApexFreelook;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.player.LocalPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Diverts MouseHandler's local player turn call while Freelook is active.
 * The normal player rotation path is untouched when Freelook is inactive.
 */
@Mixin(MouseHandler.class)
public abstract class MouseHandlerFreelookMixin {
    @Redirect(
            method = "turnPlayer(D)V",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/player/LocalPlayer;turn(DD)V"
            )
    )
    private void apex$redirectLocalPlayerTurn(LocalPlayer player, double deltaYaw, double deltaPitch) {
        if (!ApexFreelook.redirectMouseTurn(player, deltaYaw, deltaPitch)) {
            player.turn(deltaYaw, deltaPitch);
        }
    }
}
