package com.apex.client.mixin;

import net.minecraft.client.Minecraft;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Shortens vanilla's four-tick item-use repeat delay to one tick.
 * This improves consecutive use response (for example, returning to a shield after eating)
 * without changing the server's shield-disable cooldown or the duration of food use.
 */
@Mixin(Minecraft.class)
public abstract class ItemUseDelayMixin {
    @Shadow
    private int rightClickDelay;

    @Inject(
            method = "startUseItem",
            at = @At(
                    value = "FIELD",
                    target = "Lnet/minecraft/client/Minecraft;rightClickDelay:I",
                    opcode = Opcodes.PUTFIELD,
                    shift = At.Shift.AFTER
            )
    )
    private void apex$shortenItemUseDelay(CallbackInfo ci) {
        if (rightClickDelay > 1) {
            rightClickDelay = 1;
        }
    }
}
