package com.apex.client;

import com.apex.client.crystal.CrystalBreaker;
import com.apex.client.crystal.KeptCrystals;
import com.apex.client.crystal.PastKeptCrystal;
import com.apex.client.gui.ApexCrystalOptimizerScreen;
import com.apex.client.network.ApexCrystalNetwork;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

/**
 * Client-side crystal removal prediction.
 *
 * The server remains authoritative: this only hides a successfully hit crystal locally
 * while the corresponding block-sequence acknowledgement or a short timeout is pending.
 * The sequenced prediction and server opt-out protocol are adapted from Marlow's Crystal
 * Optimizer (MIT); see THIRD_PARTY_NOTICES.md.
 */
public final class ApexCrystalOptimizer {
    private static final KeptCrystals KEPT_CRYSTALS = new KeptCrystals();
    private static final CrystalBreaker CRYSTAL_BREAKER = new CrystalBreaker(KEPT_CRYSTALS);
    private static final PastKeptCrystal PAST_KEPT_CRYSTAL = new PastKeptCrystal(KEPT_CRYSTALS);

    private static volatile boolean serverOptedOut;
    private static volatile boolean noticeShown;

    private ApexCrystalOptimizer() {}

    public static boolean isActive() {
        return VisualSettings.crystalOptimizerEnabled && !serverOptedOut;
    }

    public static boolean isServerOptedOut() {
        return serverOptedOut;
    }

    public static KeptCrystals keptCrystals() {
        return KEPT_CRYSTALS;
    }

    public static CrystalBreaker crystalBreaker() {
        return CRYSTAL_BREAKER;
    }

    public static PastKeptCrystal pastKeptCrystal() {
        return PAST_KEPT_CRYSTAL;
    }

    public static void onClientTick(Minecraft client) {
        if (client != null && client.level != null && !client.isPaused()) {
            KEPT_CRYSTALS.ticked();
        }
    }

    public static void onServerOptOut(Minecraft client) {
        serverOptedOut = true;
        ApexCrystalNetwork.sendOptOutAcknowledgement();
        if (noticeShown) return;
        noticeShown = true;
        client.execute(() -> {
            if (client.player != null) {
                client.player.displayClientMessage(
                        Component.literal("[Apex] Crystal optimizer disabled by this server."),
                        false);
            }
        });
    }

    public static void onDisconnect() {
        serverOptedOut = false;
        noticeShown = false;
    }

    public static String statusText() {
        if (serverOptedOut) return "DISABLED BY SERVER  ·  RESETS WHEN YOU DISCONNECT";
        if (!VisualSettings.crystalOptimizerEnabled) return "DISABLED IN APEX SETTINGS";
        return "ACTIVE  ·  SERVER AUTHORITATIVE  ·  OPT-OUT SUPPORTED";
    }
}
