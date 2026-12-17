package com.apex.client.mixin;
import com.apex.client.ApexHud;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundSetTimePacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
/** Reads server time packets solely for the informational TPS HUD widget. */
@Mixin(ClientPacketListener.class)
public abstract class ClientPacketListenerMixin {
 @Inject(method="handleSetTime(Lnet/minecraft/network/protocol/game/ClientboundSetTimePacket;)V",at=@At("HEAD"))
 private void apex$recordServerTime(ClientboundSetTimePacket packet,CallbackInfo ci){ApexHud.recordServerTimeUpdate(packet.gameTime());}
}
