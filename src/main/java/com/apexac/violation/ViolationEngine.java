package com.apexac.violation;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Thread-safe, bounded violation accumulator. Scores decay with wall-clock time and
 * are intended for review/alerting thresholds only; the engine never punishes players.
 */
public final class ViolationEngine {
    private static final int MAX_TRACKED_PLAYERS = 1000;
    private static final int MAX_CHECKS_PER_PLAYER = 64;
    private static final int MAX_SIGNALS_PER_PLAYER = 128;

    private final Map<UUID, PlayerState> states = new ConcurrentHashMap<>();
    private final Object creationLock = new Object();
    private volatile double halfLifeSeconds;

    public ViolationEngine(double halfLifeSeconds) {
        this.halfLifeSeconds = Double.isFinite(halfLifeSeconds) && halfLifeSeconds > 0.0
                ? Math.min(halfLifeSeconds, 86_400.0) : 30.0;
    }

    public void record(CheckSignal signal) {
        if (signal == null) return;
        PlayerState state = states.get(signal.playerId());
        if (state == null) {
            synchronized (creationLock) {
                state = states.get(signal.playerId());
                if (state == null && states.size() < MAX_TRACKED_PLAYERS) {
                    state = new PlayerState();
                    states.put(signal.playerId(), state);
                }
            }
        }
        if (state == null) return;
        synchronized (state) {
            long now = System.currentTimeMillis();
            Score score = state.scores.get(signal.checkId());
            if (score == null) {
                if (state.scores.size() >= MAX_CHECKS_PER_PLAYER) {
                    String weakest = state.scores.entrySet().stream()
                            .min(Comparator.comparingDouble(e -> e.getValue().value))
                            .map(Map.Entry::getKey).orElse(null);
                    if (weakest != null) state.scores.remove(weakest);
                }
                score = new Score();
                state.scores.put(signal.checkId(), score);
            }
            decay(score, now);
            score.value = Math.min(1_000_000.0, score.value + signal.violationAdded());
            score.lastMillis = now;
            score.lastConfidence = signal.confidence();
            state.signals.addLast(signal);
            while (state.signals.size() > MAX_SIGNALS_PER_PLAYER) state.signals.removeFirst();
            state.lastEvidenceMillis = now;
        }
    }

    public double getCheckViolationLevel(UUID playerId, String checkId) {
        if (playerId == null || checkId == null) return 0.0;
        PlayerState state = states.get(playerId);
        if (state == null) return 0.0;
        synchronized (state) {
            Score score = state.scores.get(checkId);
            if (score == null) return 0.0;
            decay(score, System.currentTimeMillis());
            return score.value;
        }
    }

    public double getTotalViolationLevel(UUID playerId) {
        if (playerId == null) return 0.0;
        PlayerState state = states.get(playerId);
        if (state == null) return 0.0;
        synchronized (state) {
            long now = System.currentTimeMillis();
            double total = 0.0;
            for (Score score : state.scores.values()) {
                decay(score, now);
                total += score.value;
            }
            return total;
        }
    }

    public int getDistinctChecks(UUID playerId, long windowMillis) {
        if (playerId == null) return 0;
        PlayerState state = states.get(playerId);
        if (state == null) return 0;
        long cutoff = System.currentTimeMillis() - Math.max(0L, windowMillis);
        synchronized (state) {
            Set<String> checks = new HashSet<>();
            for (CheckSignal signal : state.signals) {
                if (signal.timestampMillis() >= cutoff) checks.add(signal.checkId());
            }
            return checks.size();
        }
    }

    public List<CheckSignal> getRecentSignals(UUID playerId, int limit) {
        if (playerId == null) return List.of();
        PlayerState state = states.get(playerId);
        if (state == null) return List.of();
        int safeLimit = Math.max(0, Math.min(MAX_SIGNALS_PER_PLAYER, limit));
        synchronized (state) {
            ArrayList<CheckSignal> result = new ArrayList<>(Math.min(safeLimit, state.signals.size()));
            var iterator = state.signals.descendingIterator();
            while (iterator.hasNext() && result.size() < safeLimit) result.add(iterator.next());
            return List.copyOf(result);
        }
    }

    public ViolationSnapshot snapshot(UUID playerId, long distinctWindowMillis) {
        if (playerId == null) return new ViolationSnapshot(null, 0.0, 0, 0, 0L);
        PlayerState state = states.get(playerId);
        if (state == null) return new ViolationSnapshot(playerId, 0.0, 0, 0, 0L);
        synchronized (state) {
            long now = System.currentTimeMillis();
            double total = 0.0;
            for (Score score : state.scores.values()) {
                decay(score, now);
                total += score.value;
            }
            long cutoff = now - Math.max(0L, distinctWindowMillis);
            Set<String> distinct = new HashSet<>();
            int recent = 0;
            for (CheckSignal signal : state.signals) {
                if (signal.timestampMillis() >= cutoff) {
                    distinct.add(signal.checkId());
                    recent++;
                }
            }
            return new ViolationSnapshot(playerId, total, distinct.size(), recent, state.lastEvidenceMillis);
        }
    }

    public void setHalfLifeSeconds(double seconds) {
        if (Double.isFinite(seconds) && seconds > 0.0) halfLifeSeconds = Math.min(seconds, 86_400.0);
    }

    public double getHalfLifeSeconds() { return halfLifeSeconds; }

    public void clearPlayer(UUID playerId) { if (playerId != null) states.remove(playerId); }
    public void clearAll() { states.clear(); }
    public int trackedPlayerCount() { return states.size(); }

    private void decay(Score score, long nowMillis) {
        if (score.lastMillis == 0L) { score.lastMillis = nowMillis; return; }
        long elapsed = Math.max(0L, nowMillis - score.lastMillis);
        if (elapsed == 0L) return;
        double factor = Math.pow(0.5, (elapsed / 1000.0) / halfLifeSeconds);
        score.value *= factor;
        if (score.value < 0.0001) score.value = 0.0;
        score.lastMillis = nowMillis;
    }

    private static final class PlayerState {
        private final Map<String, Score> scores = new HashMap<>();
        private final ArrayDeque<CheckSignal> signals = new ArrayDeque<>();
        private long lastEvidenceMillis;
    }
    private static final class Score {
        private double value;
        private double lastConfidence;
        private long lastMillis;
    }
}
