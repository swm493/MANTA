package dev.manta.app;

import org.junit.Test;

import java.util.List;

import dev.manta.app.AlertPolicy.Alert;

import static org.junit.Assert.assertEquals;

public final class AlertPolicyTest {
    private static final double UNKNOWN = Double.NaN;

    @Test
    public void everyPlaceGetsTheSameAlert() {
        assertEquals(new Alert(1, true), AlertPolicy.choose(false, false));
        assertEquals(new Alert(0.3, false), AlertPolicy.choose(false, true));
        assertEquals(new Alert(0, false), AlertPolicy.choose(true, false));
        assertEquals(new Alert(0, false), AlertPolicy.choose(true, true));
    }

    @Test
    public void soundFollowsTheNoiseAroundInTheLight() {
        assertEquals(0.05, AlertPolicy.volume(-80, 150), 1e-9);
        assertEquals(0.05, AlertPolicy.volume(-65, 150), 1e-9);
        assertEquals(0.225, AlertPolicy.volume(-52.5, 150), 1e-9);
        assertEquals(0.4, AlertPolicy.volume(-40, 150), 1e-9);
        assertEquals(0.4, AlertPolicy.volume(0, 5.1), 1e-9);
        assertEquals(0.225, AlertPolicy.volume(UNKNOWN, 150), 1e-9);
    }

    @Test
    public void soundIsLoudestInTheDark() {
        for (double lux : new double[]{0, 5, UNKNOWN}) {
            assertEquals(0.7, AlertPolicy.volume(-80, lux), 0);
        }
    }

    @Test
    public void soundGrowsToTheLoudest() {
        assertEquals(0.1, AlertPolicy.rising(0.1, 0), 1e-9);
        assertEquals(Math.sqrt(0.07), AlertPolicy.rising(0.1, 0.5), 1e-9);
        assertEquals(0.7, AlertPolicy.rising(0.1, 1), 1e-9);
        assertEquals(0.7, AlertPolicy.rising(0.1, 2), 1e-9);
        assertEquals(0.7, AlertPolicy.rising(0.7, 0.5), 1e-9);
    }

    @Test
    public void methodsTurnedOffAreDropped() {
        Alert full = new Alert(1, true);
        assertEquals(full, full.using(AlertPolicy.ALL_METHODS));
        assertEquals(full, full.using(7)); // Saved while the screen was still a method.
        assertEquals(new Alert(1, false), full.using(AlertPolicy.VIBRATION));
        assertEquals(new Alert(0, true), full.using(AlertPolicy.SOUND));
        assertEquals(new Alert(0, false), full.using(1));
    }

    @Test
    public void phoneSettingsLimitEveryAlert() {
        Alert full = new Alert(1, true);
        assertEquals(new Alert(0, false), full.limitedBy(true, false, false));
        assertEquals(new Alert(0, false), full.limitedBy(false, true, false));
        assertEquals(new Alert(1, false), full.limitedBy(false, false, true));
        assertEquals(full, full.limitedBy(false, false, false));
    }

    @Test
    public void volumeIsInDecibelsOnEveryPhone() {
        assertEquals(-20, AlertPolicy.volumeDecibels(7, 0.1), 1e-9); // Samsung reports a linear gain.
        assertEquals(-20, AlertPolicy.volumeDecibels(7, -20), 1e-9);
        assertEquals(0, AlertPolicy.volumeDecibels(15, 1), 1e-9);
        assertEquals(-96, AlertPolicy.volumeDecibels(0, 0), 1e-9);
        assertEquals(-96, AlertPolicy.volumeDecibels(0, Double.NEGATIVE_INFINITY), 1e-9);
    }

    @Test
    public void aLoudMomentBarelyMovesTheAmbientLevel() {
        assertEquals(2, AmbientSound.median(List.of(9e9, 1.0, 2.0, 9e9, 1.0, 2.0, 1.0)), 0);
    }

    @Test
    public void ambientLevelIsRelativeToFullScale() {
        assertEquals(-20 * Math.log10(32_768 / 100.0),
                AmbientSound.dbfs(AmbientSound.meanSquare(new short[]{150, -50})), 1e-9);
        assertEquals(UNKNOWN, AmbientSound.dbfs(AmbientSound.meanSquare(new short[2])), 0);
    }
}
