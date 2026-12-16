package dev.manta.app;

import org.junit.Test;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public final class BurstLimiterTest {
    private final BurstLimiter limiter = new BurstLimiter();

    private void burst(String room) {
        for (int i = 1; i < BurstLimiter.BURST_COUNT; i++) {
            assertTrue(limiter.allow(room, i));
        }
        assertFalse(limiter.allow(room, BurstLimiter.BURST_COUNT));
    }

    @Test
    public void mutesOnlyTheBusyRoom() {
        burst("A");
        assertFalse(limiter.allow("A", 1_000));
        assertTrue(limiter.allow("B", 1_000));
    }

    @Test
    public void muteEndsAfterAMinuteEvenIfMessagesKeepComing() {
        burst("A");
        long end = BurstLimiter.BURST_COUNT + BurstLimiter.MUTE_MS;
        assertFalse(limiter.allow("A", end - 1));
        assertTrue(limiter.allow("A", end));
    }

    @Test
    public void slowMessagesAreNeverMuted() {
        for (int i = 0; i < 50; i++) {
            assertTrue(limiter.allow("A", i * BurstLimiter.BURST_MS / (BurstLimiter.BURST_COUNT - 1)));
        }
    }
}
