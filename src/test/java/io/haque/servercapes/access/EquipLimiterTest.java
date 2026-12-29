package io.haque.servercapes.access;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.UUID;

import org.junit.jupiter.api.Test;

class EquipLimiterTest {
    private static final UUID ALICE = new UUID(0, 1);
    private static final UUID BOB = new UUID(0, 2);

    @Test
    void oneTryPerSecondAndPlayer() {
        EquipLimiter limiter = new EquipLimiter();
        assertTrue(limiter.allow(ALICE, 1000));
        assertFalse(limiter.allow(ALICE, 1999));
        assertTrue(limiter.allow(ALICE, 2000));
        assertTrue(limiter.allow(BOB, 1000));
    }

    @Test
    void aForgottenPlayerIsAllowedAtOnce() {
        EquipLimiter limiter = new EquipLimiter();
        assertTrue(limiter.allow(ALICE, 1000));
        limiter.forget(ALICE);
        assertTrue(limiter.allow(ALICE, 1000));
    }
}
