package dev.manta.app;

import org.junit.Test;

import dev.manta.app.AlertPolicy.Situation;

import static org.junit.Assert.assertEquals;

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

    private static Situation estimate(float acceleration, float rotation, float lux,
            boolean interactive) {
        SituationEstimator estimator = fill(200, acceleration, rotation);
        estimator.setLight(lux);
        return estimator.estimate(200 * STEP_NS, interactive);
    }

    @Test
    public void recognizesEachSituation() {
        assertEquals(Situation.ON_BODY, estimate(5, 2, 0, false));
        assertEquals(Situation.UNCERTAIN, estimate(11, 5, 165, false));
        assertEquals(Situation.AWAY_FROM_BODY, estimate(.007f, .0007f, 252, true));
        assertEquals(Situation.AWAY_FROM_BODY, estimate(.007f, .0007f, 0, false));
        assertEquals(Situation.ON_BODY, estimate(.02f, .013f, 0, true));
        assertEquals(Situation.ON_BODY, estimate(.07f, .017f, 46, false));
        assertEquals(Situation.LOOKING, estimate(.07f, .017f, 46, true));
    }

    @Test
    public void missingReadingsAreUncertain() {
        assertEquals(Situation.UNCERTAIN, new SituationEstimator().estimate(0, true));
        assertEquals(Situation.UNCERTAIN, estimate(.07f, .017f, Float.NaN, true));
        SituationEstimator sparse = fill(SituationEstimator.MIN_SAMPLES - 1, 5, 2);
        assertEquals(Situation.UNCERTAIN, sparse.estimate(SituationEstimator.MIN_SAMPLES * STEP_NS, false));
    }

    @Test
    public void ignoresSamplesOlderThanTheWindow() {
        SituationEstimator estimator = fill(200, 5, 2);
        assertEquals(Situation.UNCERTAIN,
                estimator.estimate(200 * STEP_NS + SituationEstimator.WINDOW_NS + 1, false));
    }
}
