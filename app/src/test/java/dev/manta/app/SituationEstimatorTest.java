package dev.manta.app;

import org.junit.Test;

import dev.manta.app.AlertPolicy.Situation;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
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

    private static Situation estimate(float acceleration, float rotation) {
        return fill(200, acceleration, rotation).estimate(200 * STEP_NS);
    }

    @Test
    public void recognizesEachSituation() {
        assertEquals(Situation.ON_BODY, estimate(5, 2));
        assertEquals(Situation.UNCERTAIN, estimate(11, 5));
        assertEquals(Situation.AWAY_FROM_BODY, estimate(.007f, .0007f));
        assertEquals(Situation.ON_BODY, estimate(.02f, .013f));
        assertEquals(Situation.UNCERTAIN, estimate(.007f, .003f));
    }

    @Test
    public void onlyBrightLightShowsThePhoneIsInTheOpen() {
        SituationEstimator estimator = new SituationEstimator();
        assertFalse(estimator.inTheOpen());
        estimator.setLight(5);
        assertFalse(estimator.inTheOpen());
        estimator.setLight(12);
        assertTrue(estimator.inTheOpen());
        estimator.setLight(0);
        assertFalse(estimator.inTheOpen());
    }

    @Test
    public void onlyAReadingOfDimLightCountsAsDark() {
        SituationEstimator estimator = new SituationEstimator();
        assertFalse(estimator.dark());
        estimator.setLight(5);
        assertTrue(estimator.dark());
        estimator.setLight(12);
        assertFalse(estimator.dark());
    }

    @Test
    public void walkingCountsAsMovingButHoldingDoesNot() {
        assertTrue(fill(200, 5, 2).moving());
        assertFalse(fill(200, .02f, .013f).moving());
        assertFalse(new SituationEstimator().moving());
    }

    @Test
    public void missingReadingsAreUncertain() {
        assertEquals(Situation.UNCERTAIN, new SituationEstimator().estimate(0));
        SituationEstimator sparse = fill(SituationEstimator.MIN_SAMPLES - 1, 5, 2);
        assertEquals(Situation.UNCERTAIN, sparse.estimate(SituationEstimator.MIN_SAMPLES * STEP_NS));
    }

    @Test
    public void ignoresSamplesOlderThanTheWindow() {
        SituationEstimator estimator = fill(200, 5, 2);
        assertEquals(Situation.UNCERTAIN,
                estimator.estimate(200 * STEP_NS + SituationEstimator.WINDOW_NS + 1));
    }
}
