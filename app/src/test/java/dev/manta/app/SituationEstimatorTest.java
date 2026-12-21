package dev.manta.app;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public final class SituationEstimatorTest {
    private static final long STEP_NS = 20_000_000;

    private static SituationEstimator fill(int samples, float acceleration, float rotation) {
        SituationEstimator estimator = new SituationEstimator();
        for (int i = 1; i <= samples; i++) {
            estimator.addAcceleration(i * STEP_NS, new float[]{acceleration, 0, 0});
            estimator.addRotation(i * STEP_NS, new float[]{0, rotation, 0});
        }
        return estimator;
    }

    @Test
    public void dimLightAndNoReadingCountAsDark() {
        SituationEstimator estimator = new SituationEstimator();
        assertTrue(estimator.dark());
        estimator.setLight(5);
        assertTrue(estimator.dark());
        estimator.setLight(12);
        assertFalse(estimator.dark());
    }

    @Test
    public void facingFollowsGravity() {
        SituationEstimator estimator = new SituationEstimator();
        assertTrue(Double.isNaN(estimator.facing()));
        estimator.setGravity(new float[]{0, 0, 9.81f});
        assertEquals(1, estimator.facing(), 1e-6);
        estimator.setGravity(new float[]{0, 0, -9.81f});
        assertEquals(-1, estimator.facing(), 1e-6);
    }

    @Test
    public void motionIsResampledEvenlyAndNeedsTheWholeTime() {
        SituationEstimator estimator = new SituationEstimator();
        for (int i = 0; i <= 80; i++) { // 40 Hz for 2 s, with x rising by 1 a second.
            long timeNs = i * 25_000_000L;
            estimator.addAcceleration(timeNs, new float[]{timeNs / 1e9f, 0, 0});
            estimator.addRotation(timeNs, new float[]{0, 0, -timeNs / 1e9f});
        }
        float[][] motion = estimator.motion(1, 50, 2_000_000_000L);
        assertEquals(50, motion[0].length);
        for (int i = 0; i < 50; i++) {
            assertEquals(1 + i / 50f, motion[0][i], 1e-5);
            assertEquals(-1 - i / 50f, motion[5][i], 1e-5);
        }
        assertNull(estimator.motion(3, 50, 2_000_000_000L));
        assertNull(estimator.motion(1, 50, 9_000_000_000L));
    }

    @Test
    public void ignoresSamplesOlderThanTheWindow() {
        SituationEstimator estimator = fill(200, 5, 2);
        assertEquals(5, estimator.accelerationRms(), 1e-6);
        estimator.addAcceleration(1_000 * STEP_NS, new float[]{1, 0, 0});
        assertEquals(1, estimator.accelerationRms(), 1e-6);
        assertTrue(Double.isNaN(new SituationEstimator().accelerationRms()));
    }
}
