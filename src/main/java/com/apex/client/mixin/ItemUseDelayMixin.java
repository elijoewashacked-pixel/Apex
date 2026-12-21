package com.apex.client.mixin;

import net.minecraft.client.Minecraft;
import net.minecraft.world.item.Items;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Shortens the re-use delay only when a shield has actually begun being used.
 * Ordinary block placement and all other item interactions keep vanilla timing.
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
    private void apex$shortenShieldUseDelay(CallbackInfo ci) {
        Minecraft client = (Minecraft) (Object) this;
        if (rightClickDelay > 1
                && client.player != null
                && client.player.isUsingItem()
                && client.player.getUseItem().is(Items.SHIELD)) {
            rightClickDelay = 1;
        }
    }
}
