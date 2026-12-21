package com.apex.client.crystal;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.boss.enderdragon.EndCrystal;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;

/**
 * Lets a click pass a locally hidden crystal only when it would have targeted another
 * crystal, or lets an end-crystal placement pass through to a valid obsidian/bedrock base.
 */
public final class PastKeptCrystal {
    private final KeptCrystals keptCrystals;
    private HitResult crosshair;
    private EntityHitResult nextCrystal;
    private BlockHitResult crystalBase;

    public PastKeptCrystal(KeptCrystals keptCrystals) {
        this.keptCrystals = keptCrystals;
    }

    private static boolean isCrystal(ItemStack stack) {
        return stack.is(Items.END_CRYSTAL);
    }

    public void attackStarted(Minecraft client) {
        HitResult behind = behindKeptCrystal(client);
        if (behind instanceof EntityHitResult target && target.getEntity() instanceof EndCrystal) {
            crosshair = client.hitResult;
            nextCrystal = target;
            client.hitResult = target;
        }
    }

    public void attackEnded(Minecraft client) {
        if (nextCrystal != null) client.hitResult = crosshair;
        crosshair = null;
        nextCrystal = null;
    }

    public void useStarted(Minecraft client) {
        LocalPlayer player = client.player;
        if (player == null
                || (!isCrystal(player.getMainHandItem()) && !isCrystal(player.getOffhandItem()))) {
            return;
        }

        HitResult behind = behindKeptCrystal(client);
        if (!(behind instanceof BlockHitResult block) || block.getType() != HitResult.Type.BLOCK) return;

        ClientLevel level = client.level;
        if (level == null) return;
        BlockPos pos = block.getBlockPos();
        BlockState state = level.getBlockState(pos);
        if ((!state.is(Blocks.OBSIDIAN) && !state.is(Blocks.BEDROCK))
                || !level.isEmptyBlock(pos.above())) {
            return;
        }

        crosshair = client.hitResult;
        crystalBase = block;
    }

    public void handTried(Minecraft client, ItemStack stack) {
        if (crystalBase != null) {
            client.hitResult = isCrystal(stack) ? crystalBase : crosshair;
        }
    }

    public void useEnded(Minecraft client) {
        if (crystalBase != null) client.hitResult = crosshair;
        crosshair = null;
        crystalBase = null;
    }

    private HitResult behindKeptCrystal(Minecraft client) {
        LocalPlayer player = client.player;
        ClientLevel level = client.level;
        if (player == null || level == null || player.isSpectator()) return null;
        if (!(client.hitResult instanceof EntityHitResult target)
                || !keptCrystals.isHidden(target.getEntity())) {
            return null;
        }
        return keptCrystals.seePast(() -> pick(client, player));
    }

    private static HitResult pick(Minecraft client, LocalPlayer player) {
        // GameRenderer.pick only writes its answer into Minecraft, so restore both fields afterward.
        HitResult previousHit = client.hitResult;
        Entity previousEntity = client.crosshairPickEntity;
        client.gameRenderer.pick(1.0F);
        HitResult behind = client.hitResult;
        client.hitResult = previousHit;
        client.crosshairPickEntity = previousEntity;
        return behind;
    }
}
