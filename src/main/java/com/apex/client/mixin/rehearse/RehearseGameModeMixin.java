package com.apex.client.mixin.rehearse;

import com.apex.client.rehearse.ApexNativeReplayRecorder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Records user-issued interactions without changing their result or timing. */
@Mixin(MultiPlayerGameMode.class)
public abstract class RehearseGameModeMixin {
    @Inject(method = "startDestroyBlock", at = @At("HEAD"))
    private void apex$rehearse$startDestroyBlock(BlockPos pos, Direction direction,
                                                 CallbackInfoReturnable<Boolean> cir) {
        ApexNativeReplayRecorder.recordInteraction("block_break_start",
                pos.getX(), pos.getY(), pos.getZ(), -1, direction.name());
    }

    @Inject(method = "useItemOn", at = @At("HEAD"))
    private void apex$rehearse$useItemOn(LocalPlayer player, InteractionHand hand,
                                         BlockHitResult hit,
                                         CallbackInfoReturnable<InteractionResult> cir) {
        BlockPos pos = hit.getBlockPos();
        ApexNativeReplayRecorder.recordInteraction("block_interact",
                pos.getX(), pos.getY(), pos.getZ(), -1, hand.name());
    }

    @Inject(method = "useItem", at = @At("HEAD"))
    private void apex$rehearse$useItem(Player player, InteractionHand hand,
                                       CallbackInfoReturnable<InteractionResult> cir) {
        ItemStack stack = player.getItemInHand(hand);
        String item = String.valueOf(BuiltInRegistries.ITEM.getKey(stack.getItem()));
        BlockPos pos = player.blockPosition();
        ApexNativeReplayRecorder.recordInteraction("item_use",
                pos.getX(), pos.getY(), pos.getZ(), -1, hand.name() + ":" + item);
    }

    @Inject(method = "attack", at = @At("HEAD"))
    private void apex$rehearse$attack(Player player, Entity target, CallbackInfo ci) {
        BlockPos pos = target.blockPosition();
        String detail = String.valueOf(BuiltInRegistries.ENTITY_TYPE.getKey(target.getType()))
                + ":" + target.getUUID();
        ApexNativeReplayRecorder.recordInteraction("entity_attack",
                pos.getX(), pos.getY(), pos.getZ(), target.getId(), detail);
    }

    @Inject(method = "interact", at = @At("HEAD"))
    private void apex$rehearse$interact(Player player, Entity target, InteractionHand hand,
                                        CallbackInfoReturnable<InteractionResult> cir) {
        BlockPos pos = target.blockPosition();
        ApexNativeReplayRecorder.recordInteraction("entity_interact",
                pos.getX(), pos.getY(), pos.getZ(), target.getId(), hand.name());
    }
}
