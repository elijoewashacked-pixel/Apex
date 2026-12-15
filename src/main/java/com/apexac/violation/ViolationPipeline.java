package com.apexac.violation;

import com.apexac.alert.AlertService;
import com.apexac.check.CheckRegistry;
import com.apexac.evidence.EvidenceService;
import com.apexac.punishment.PunishmentManager;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

import java.util.Objects;

/** Central route from a detection signal to bounded evidence, staff alerts and optional policy. */
public final class ViolationPipeline {
    private final Plugin plugin;
    private final ViolationEngine engine;
    private final CheckRegistry registry;
    private final EvidenceService evidence;
    private final AlertService alerts;
    private final PunishmentManager punishments;

    public ViolationPipeline(Plugin plugin, ViolationEngine engine, CheckRegistry registry,
                             EvidenceService evidence, AlertService alerts, PunishmentManager punishments) {
        this.plugin = Objects.requireNonNull(plugin, "plugin");
        this.engine = Objects.requireNonNull(engine, "engine");
        this.registry = Objects.requireNonNull(registry, "registry");
        this.evidence = Objects.requireNonNull(evidence, "evidence");
        this.alerts = alerts;
        this.punishments = punishments;
    }

    public void accept(CheckSignal signal) {
        if (signal == null || !plugin.isEnabled()) return;
        if (!Bukkit.isPrimaryThread()) {
            try {
                Bukkit.getScheduler().runTask(plugin, () -> accept(signal));
            } catch (RuntimeException ignored) {
                // Scheduler shutdown or plugin disable can race a custom async signal;
                // drop it rather than touching Bukkit APIs from the caller thread.
            }
            return;
        }
        engine.record(signal);
        registry.recordViolation(signal.playerId(), signal.checkId(), signal.violationAdded());
        double total = engine.getTotalViolationLevel(signal.playerId());
        evidence.record(signal, total);
        Player player = Bukkit.getPlayer(signal.playerId());
        int ping = player == null ? -1 : player.getPing();
        double tps = 20.0;
        try {
            double[] recentTps = Bukkit.getTPS();
            if (recentTps != null && recentTps.length > 0 && Double.isFinite(recentTps[0])) {
                tps = Math.max(0.0, Math.min(20.0, recentTps[0]));
            }
        } catch (RuntimeException | LinkageError ignored) {
            // Keep the neutral default when TPS reporting is unavailable.
        }
        if (alerts != null) alerts.publish(signal, total, ping, tps);
        if (punishments != null) punishments.evaluate(signal, total);
    }
}
