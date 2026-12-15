package com.apexac.storage;

import com.apexac.violation.CheckSignal;
import org.bukkit.plugin.Plugin;

import java.io.File;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.Statement;
import java.util.Objects;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import java.util.logging.Level;

/** Single-writer, bounded-queue SQLite store. No JDBC operation runs on the server thread. */
public final class DatabaseManager implements AutoCloseable {
    private final Plugin plugin;
    private final File file;
    private final ThreadPoolExecutor executor;
    private final int retentionDays;
    private final int busyTimeoutMillis;
    private final String journalMode;
    private final AtomicLong lastQueueWarningMillis = new AtomicLong();
    private volatile boolean enabled;
    private volatile boolean ready;
    private Connection connection; // accessed only by executor's single worker

    public DatabaseManager(Plugin plugin, File file, boolean enabled) {
        this(plugin, file, enabled, 30, 2048, "WAL", 5000);
    }

    public DatabaseManager(Plugin plugin, File file, boolean enabled, int retentionDays) {
        this(plugin, file, enabled, retentionDays, 2048, "WAL", 5000);
    }

    public DatabaseManager(Plugin plugin, File file, boolean enabled, int retentionDays,
                           int maxPendingWrites, String journalMode, int busyTimeoutMillis) {
        this.plugin = Objects.requireNonNull(plugin, "plugin");
        this.file = Objects.requireNonNull(file, "file");
        this.enabled = enabled;
        this.retentionDays = Math.max(0, Math.min(3650, retentionDays));
        this.busyTimeoutMillis = Math.max(100, Math.min(60_000, busyTimeoutMillis));
        this.journalMode = normalizeJournalMode(journalMode);
        int safeQueueCapacity = Math.max(64, Math.min(8192, maxPendingWrites));
        this.executor = new ThreadPoolExecutor(1, 1, 0L, TimeUnit.MILLISECONDS,
                new ArrayBlockingQueue<>(safeQueueCapacity), runnable -> {
                    Thread thread = new Thread(runnable, "APEX-AC-SQLite");
                    thread.setDaemon(true);
                    return thread;
                }, new ThreadPoolExecutor.AbortPolicy());
    }

    public void start() {
        if (!enabled) return;
        submit(() -> {
            try {
                File parent = file.getParentFile();
                if (parent != null && !parent.exists() && !parent.mkdirs()) {
                    throw new IllegalStateException("Unable to create database directory " + parent);
                }
                Class.forName("org.sqlite.JDBC");
                connection = DriverManager.getConnection("jdbc:sqlite:" + file.getAbsolutePath());
                try (Statement statement = connection.createStatement()) {
                    statement.execute("PRAGMA journal_mode=" + journalMode);
                    statement.execute("PRAGMA busy_timeout=" + busyTimeoutMillis);
                    statement.execute("CREATE TABLE IF NOT EXISTS evidence ("
                            + "id INTEGER PRIMARY KEY AUTOINCREMENT, player_uuid TEXT NOT NULL, "
                            + "check_id TEXT NOT NULL, check_name TEXT NOT NULL, category TEXT NOT NULL, "
                            + "server_tick INTEGER NOT NULL, timestamp_ms INTEGER NOT NULL, "
                            + "confidence REAL NOT NULL, violation_added REAL NOT NULL, violation_total REAL NOT NULL, detail TEXT NOT NULL)");
                    statement.execute("CREATE INDEX IF NOT EXISTS idx_evidence_player_time ON evidence(player_uuid, timestamp_ms DESC)");
                }
                if (retentionDays > 0) {
                    try (PreparedStatement cleanup = connection.prepareStatement(
                            "DELETE FROM evidence WHERE timestamp_ms < ?")) {
                        cleanup.setLong(1, System.currentTimeMillis() - TimeUnit.DAYS.toMillis(retentionDays));
                        cleanup.executeUpdate();
                    }
                }
                ready = true;
                plugin.getLogger().info("SQLite evidence storage initialized.");
            } catch (Exception ex) {
                ready = false;
                enabled = false;
                plugin.getLogger().log(Level.SEVERE, "SQLite evidence storage could not be initialized; continuing in memory-only mode.", ex);
                closeConnection();
            }
        });
    }

    public void save(CheckSignal signal, double violationTotal) {
        if (!enabled || signal == null) return;
        submit(() -> {
            if (!ready || connection == null) return;
            try (PreparedStatement statement = connection.prepareStatement(
                    "INSERT INTO evidence(player_uuid,check_id,check_name,category,server_tick,timestamp_ms,confidence,violation_added,violation_total,detail) VALUES(?,?,?,?,?,?,?,?,?,?)")) {
                statement.setString(1, signal.playerId().toString());
                statement.setString(2, signal.checkId());
                statement.setString(3, signal.checkName());
                statement.setString(4, signal.category());
                statement.setLong(5, signal.serverTick());
                statement.setLong(6, signal.timestampMillis());
                statement.setDouble(7, signal.confidence());
                statement.setDouble(8, signal.violationAdded());
                statement.setDouble(9, Math.max(0.0, violationTotal));
                statement.setString(10, signal.detail());
                statement.executeUpdate();
            } catch (Exception ex) {
                plugin.getLogger().log(Level.WARNING, "Could not persist APEX AC evidence.", ex);
            }
        });
    }

    public boolean isEnabled() { return enabled; }
    public boolean isReady() { return ready; }
    public int queuedTasks() { return executor.getQueue().size(); }

    private void submit(Runnable task) {
        if (executor.isShutdown()) return;
        try {
            executor.execute(task);
        } catch (java.util.concurrent.RejectedExecutionException ex) {
            long now = System.currentTimeMillis();
            long previous = lastQueueWarningMillis.get();
            if (now - previous >= 60_000L && lastQueueWarningMillis.compareAndSet(previous, now)) {
                plugin.getLogger().warning("APEX AC database queue is full; dropping non-critical evidence writes (warning rate limited to once per minute).");
            }
        }
    }

    @Override
    public void close() {
        if (executor.isShutdown()) return;
        try {
            executor.execute(this::closeConnection);
        } catch (java.util.concurrent.RejectedExecutionException ignored) {
            // If the bounded queue is full, wait for the current work to drain and close below.
        }
        executor.shutdown();
        try {
            if (!executor.awaitTermination(3, TimeUnit.SECONDS)) {
                executor.shutdownNow();
                executor.awaitTermination(1, TimeUnit.SECONDS);
            }
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            executor.shutdownNow();
        }
        if (executor.isTerminated() && connection != null) closeConnection();
        ready = false;
        enabled = false;
    }

    private static String normalizeJournalMode(String requested) {
        if (requested == null) return "WAL";
        return switch (requested.trim().toUpperCase(java.util.Locale.ROOT)) {
            case "DELETE", "TRUNCATE", "PERSIST", "MEMORY", "WAL" -> requested.trim().toUpperCase(java.util.Locale.ROOT);
            default -> "WAL";
        };
    }

    private void closeConnection() {
        if (connection == null) return;
        try { connection.close(); }
        catch (Exception ex) { plugin.getLogger().log(Level.WARNING, "Error closing SQLite connection.", ex); }
        finally { connection = null; }
    }
}
