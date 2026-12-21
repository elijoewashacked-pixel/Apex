package com.apex.client.network;

import com.apex.client.ApexCrystalOptimizer;

import net.fabricmc.fabric.api.client.networking.v1.ClientConfigurationConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import org.jetbrains.annotations.NotNull;

/**
 * Implements the opt-out and challenge channels used by Marlow's Crystal Optimizer,
 * so compatible servers can explicitly disable this client-side prediction feature.
 */
public final class ApexCrystalNetwork {
    private ApexCrystalNetwork() {}

    public static void register() {
        PayloadTypeRegistry.configurationS2C().register(OptOutPayload.TYPE, OptOutPayload.STREAM_CODEC);
        PayloadTypeRegistry.playS2C().register(OptOutPayload.TYPE, OptOutPayload.STREAM_CODEC);
        PayloadTypeRegistry.playS2C().register(ChallengePayload.TYPE, ChallengePayload.STREAM_CODEC);
        PayloadTypeRegistry.playC2S().register(OptOutAckPayload.TYPE, OptOutAckPayload.STREAM_CODEC);
        PayloadTypeRegistry.playC2S().register(VersionPayload.TYPE, VersionPayload.STREAM_CODEC);
        PayloadTypeRegistry.playC2S().register(ChallengeResponsePayload.TYPE, ChallengeResponsePayload.STREAM_CODEC);

        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> {
            ApexCrystalOptimizer.onDisconnect();
            if (!client.isLocalServer()) ClientPlayNetworking.send(new VersionPayload());
        });
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> ApexCrystalOptimizer.onDisconnect());
        ClientConfigurationConnectionEvents.DISCONNECT.register((handler, client) -> ApexCrystalOptimizer.onDisconnect());

        ClientPlayNetworking.registerGlobalReceiver(OptOutPayload.TYPE,
                (payload, context) -> ApexCrystalOptimizer.onServerOptOut(context.client()));
        ClientPlayNetworking.registerGlobalReceiver(ChallengePayload.TYPE,
                (payload, context) -> ClientPlayNetworking.send(new ChallengeResponsePayload(payload.challengeId())));
    }

    public static void sendOptOutAcknowledgement() {
        ClientPlayNetworking.send(new OptOutAckPayload());
    }

    private static Identifier channel(String path) {
        return Identifier.fromNamespaceAndPath("marlowcrystal", path);
    }

    public record OptOutPayload() implements CustomPacketPayload {
        public static final Type<OptOutPayload> TYPE = new Type<>(channel("opt_out"));
        public static final StreamCodec<FriendlyByteBuf, OptOutPayload> STREAM_CODEC = new StreamCodec<>() {
            @Override public void encode(@NotNull FriendlyByteBuf buffer, @NotNull OptOutPayload value) {}
            @Override public @NotNull OptOutPayload decode(@NotNull FriendlyByteBuf buffer) { return new OptOutPayload(); }
        };
        @Override public @NotNull Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    public record ChallengePayload(int challengeId) implements CustomPacketPayload {
        public static final Type<ChallengePayload> TYPE = new Type<>(channel("challenge"));
        public static final StreamCodec<FriendlyByteBuf, ChallengePayload> STREAM_CODEC = new StreamCodec<>() {
            @Override public void encode(@NotNull FriendlyByteBuf buffer, @NotNull ChallengePayload value) {
                buffer.writeInt(value.challengeId());
            }
            @Override public @NotNull ChallengePayload decode(@NotNull FriendlyByteBuf buffer) {
                return new ChallengePayload(buffer.readInt());
            }
        };
        @Override public @NotNull Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    public record OptOutAckPayload() implements CustomPacketPayload {
        public static final Type<OptOutAckPayload> TYPE = new Type<>(channel("opt_out_ack"));
        public static final StreamCodec<FriendlyByteBuf, OptOutAckPayload> STREAM_CODEC = new StreamCodec<>() {
            @Override public void encode(@NotNull FriendlyByteBuf buffer, @NotNull OptOutAckPayload value) {}
            @Override public @NotNull OptOutAckPayload decode(@NotNull FriendlyByteBuf buffer) { return new OptOutAckPayload(); }
        };
        @Override public @NotNull Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    public record ChallengeResponsePayload(int challengeId) implements CustomPacketPayload {
        public static final Type<ChallengeResponsePayload> TYPE = new Type<>(channel("challenge_response"));
        public static final StreamCodec<FriendlyByteBuf, ChallengeResponsePayload> STREAM_CODEC = new StreamCodec<>() {
            @Override public void encode(@NotNull FriendlyByteBuf buffer, @NotNull ChallengeResponsePayload value) {
                buffer.writeInt(value.challengeId());
            }
            @Override public @NotNull ChallengeResponsePayload decode(@NotNull FriendlyByteBuf buffer) {
                return new ChallengeResponsePayload(buffer.readInt());
            }
        };
        @Override public @NotNull Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    /** Version 2.0.0 protocol fields; the first four fields retain compatibility with older servers. */
    public record VersionPayload() implements CustomPacketPayload {
        public static final Type<VersionPayload> TYPE = new Type<>(channel("version"));
        public static final StreamCodec<FriendlyByteBuf, VersionPayload> STREAM_CODEC = new StreamCodec<>() {
            @Override public void encode(@NotNull FriendlyByteBuf buffer, @NotNull VersionPayload value) {
                buffer.writeVarInt(2);
                buffer.writeVarInt(0);
                buffer.writeVarInt(0);
                buffer.writeBoolean(false);
                buffer.writeVarInt(0); // Fabric
                buffer.writeUtf("", 40); // no upstream source commit is claimed
                buffer.writeBoolean(false);
                buffer.writeLong(0L);
            }
            @Override public @NotNull VersionPayload decode(@NotNull FriendlyByteBuf buffer) {
                // This payload is serverbound; keep a defensive decoder for the registered codec.
                buffer.skipBytes(buffer.readableBytes());
                return new VersionPayload();
            }
        };
        @Override public @NotNull Type<? extends CustomPacketPayload> type() { return TYPE; }
    }
}
