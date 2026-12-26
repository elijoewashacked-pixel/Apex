package com.apex.client.mixin.rehearse;

import com.apex.client.rehearse.ApexNativeReplayRecorder;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Captures client-applied block deltas and deterministic level events. */
@Mixin(ClientLevel.class)
public abstract class RehearseClientLevelMixin {
    @Inject(method = "setBlock", at = @At("HEAD"))
    private void apex$rehearse$recordBlockChange(BlockPos pos, BlockState nextState,
                                                 int flags, int maxUpdateDepth,
                                                 CallbackInfoReturnable<Boolean> cir) {
        if (pos == null || nextState == null) return;
        BlockState previousState = ((ClientLevel) (Object) this).getBlockState(pos);
        ApexNativeReplayRecorder.recordBlockChange(pos, previousState, nextState, flags);
    }

    @Inject(method = "levelEvent", at = @At("HEAD"))
    private void apex$rehearse$recordLevelEvent(Entity source, int eventId,
                                                BlockPos pos, int data,
                                                CallbackInfo ci) {
        ApexNativeReplayRecorder.recordLevelEvent(source, eventId, pos, data);
    }

    @Inject(method = "globalLevelEvent", at = @At("HEAD"))
    private void apex$rehearse$recordGlobalLevelEvent(int eventId, BlockPos pos,
                                                      int data, CallbackInfo ci) {
        ApexNativeReplayRecorder.recordLevelEvent(null, eventId, pos, data);
    }
}
