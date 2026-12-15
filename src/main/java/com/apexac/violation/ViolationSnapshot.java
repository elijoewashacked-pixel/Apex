package com.apexac.violation;

import java.util.UUID;

public record ViolationSnapshot(
        UUID playerId,
        double totalViolationLevel,
        int distinctChecksInWindow,
        int recentSignals,
        long lastEvidenceMillis
) { }
