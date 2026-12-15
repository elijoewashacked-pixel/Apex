package com.apexac.check;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;
import java.util.UUID;

class CheckRegistryTest {
    @Test
    void idsAreCaseInsensitiveAndDuplicateRegistrationIsRejected() {
        CheckRegistry registry = new CheckRegistry();
        Check check = new TestCheck("Reach");
        registry.register(check);
        assertSame(check, registry.get("REACH"));
        assertThrows(IllegalArgumentException.class, () -> registry.register(new TestCheck("reach")));
    }

    @Test
    void violationTotalsCanBeReadAndClearedPerPlayer() {
        CheckRegistry registry = new CheckRegistry();
        UUID player = UUID.randomUUID();
        registry.register(new TestCheck("Reach"));
        registry.recordViolation(player, "Reach", 1.25);
        registry.recordViolation(player, "reach", 0.75);
        assertEquals(2.0, registry.getViolationLevel(player, "REACH"), 0.00001);
        registry.clearPlayer(player);
        assertEquals(0.0, registry.getViolationLevel(player, "reach"));
    }

    @Test
    void onlyRegisteredChecksAccrueTotalsAndUnregisterClearsThem() {
        CheckRegistry registry = new CheckRegistry();
        UUID player = UUID.randomUUID();
        registry.recordViolation(player, "unknown", 5.0);
        assertEquals(0.0, registry.getViolationLevel(player, "unknown"));

        registry.register(new TestCheck("Reach"));
        registry.recordViolation(player, "Reach", 2.0);
        assertEquals(2.0, registry.getViolationLevel(player, "Reach"));
        registry.unregister("reach");
        assertEquals(0.0, registry.getViolationLevel(player, "Reach"));
    }

    @Test
    void violationTotalsSaturateInsteadOfOverflowing() {
        CheckRegistry registry = new CheckRegistry();
        UUID player = UUID.randomUUID();
        registry.register(new TestCheck("Reach"));
        for (int i = 0; i < 20_000; i++) registry.recordViolation(player, "Reach", 100.0);
        assertEquals(1_000_000.0, registry.getViolationLevel(player, "Reach"), 0.00001);
    }

    private static final class TestCheck extends AbstractCheck {
        private TestCheck(String id) { super(id, id, CheckCategory.COMBAT); }
    }
}
