package com.apexac.violation;

import java.util.UUID;

/** A single conservative detection observation. It is evidence, not an automatic punishment. */
public record CheckSignal(
        UUID playerId,
        String checkId,
        String checkName,
        String category,
        long serverTick,
        long timestampMillis,
        double confidence,
        double violationAdded,
        String detail
) {
    public CheckSignal {
        if (playerId == null) throw new IllegalArgumentException("playerId");
        if (checkId == null || checkId.isBlank()) throw new IllegalArgumentException("checkId");
        checkId = sanitize(checkId, 64);
        checkName = sanitize(checkName == null ? checkId : checkName, 96);
        if (checkName.isBlank()) checkName = checkId;
        category = sanitize(category == null ? "OTHER" : category, 32);
        if (category.isBlank()) category = "OTHER";
        serverTick = Math.max(0L, serverTick);
        long now = System.currentTimeMillis();
        if (timestampMillis <= 0L || timestampMillis > now) timestampMillis = now;
        if (!Double.isFinite(confidence)) confidence = 0.0;
        confidence = Math.max(0.0, Math.min(1.0, confidence));
        if (!Double.isFinite(violationAdded) || violationAdded < 0.0) violationAdded = 0.0;
        violationAdded = Math.min(100.0, violationAdded);
        detail = sanitize(detail, 240);
    }

    private static String sanitize(String value, int max) {
        if (value == null) return "";
        String safe = value.replace('\n', ' ').replace('\r', ' ').replace('\t', ' ').trim();
        return safe.length() <= max ? safe : safe.substring(0, max);
    }
}
