package dev.manta.app;

import org.junit.Test;

import java.util.List;

import dev.manta.app.AlertPolicy.Alert;
import dev.manta.app.AlertPolicy.Situation;
import dev.manta.app.AlertPolicy.Visual;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public final class AlertPolicyTest {
    private static final double UNKNOWN = Double.NaN;

    @Test
    public void onlyTheLevelsThatFitTheSituationVary() {
        for (double acceleration : new double[]{0, 4, UNKNOWN}) {
            for (double ambient : new double[]{-80, -30, UNKNOWN}) {
                assertEquals(new Alert(0, 0, Visual.BANNER), choose(Situation.LOOKING, acceleration, ambient));
                assertEquals(new Alert(1, 0.7, Visual.NONE), choose(Situation.INSIDE, acceleration, ambient));
                assertEquals(new Alert(0.6, 0.3, Visual.WAKE_SCREEN),
                        choose(Situation.UNCERTAIN, acceleration, ambient));
            }
        }
    }

    @Test
    public void heldVibratesMoreTheMoreItMoves() {
        checkHeld(0.3, 0);
        checkHeld(0.3, 0.5);
        checkHeld(0.65, 2);
        checkHeld(1, 3.5);
        checkHeld(1, 9);
        checkHeld(0.65, UNKNOWN);
    }

    private static void checkHeld(double vibration, double acceleration) {
        Alert alert = choose(Situation.HELD, acceleration, -30);
        assertEquals(vibration, alert.vibration(), 1e-9);
        assertEquals(0, alert.sound(), 0);
    }

    @Test
    public void outsideFollowsTheNoiseAround() {
        checkOutside(0.3, 0.05, -80);
        checkOutside(0.3, 0.05, -65);
        checkOutside(0.65, 0.225, -52.5);
        checkOutside(1, 0.4, -40);
        checkOutside(1, 0.4, 0);
        checkOutside(0.65, 0.225, UNKNOWN);
    }

    private static void checkOutside(double vibration, double sound, double ambient) {
        Alert alert = choose(Situation.OUTSIDE, 9, ambient);
        assertEquals(vibration, alert.vibration(), 1e-9);
        assertEquals(sound, alert.sound(), 1e-9);
    }

    @Test
    public void theScreenWakesOnlyInTheDark() {
        for (Situation situation : new Situation[]{Situation.HELD, Situation.OUTSIDE}) {
            assertEquals(Visual.WAKE_SCREEN, AlertPolicy.choose(situation, 0, -65, true, false).visual());
            assertEquals(Visual.NONE, AlertPolicy.choose(situation, 0, -65, false, false).visual());
        }
    }

    private static Alert choose(Situation situation, double acceleration, double ambient) {
        return AlertPolicy.choose(situation, acceleration, ambient, true, false);
    }

    @Test
    public void meetingsAllowNoSoundAndOnlyWeakVibration() {
        assertEquals(new Alert(0, 0, Visual.BANNER), meeting(Situation.LOOKING));
        assertEquals(new Alert(0.3, 0, Visual.WAKE_SCREEN), meeting(Situation.HELD));
        assertEquals(new Alert(0.3, 0, Visual.WAKE_SCREEN), meeting(Situation.OUTSIDE));
        assertEquals(new Alert(0.3, 0, Visual.NONE), meeting(Situation.INSIDE));
        assertEquals(new Alert(0.3, 0, Visual.WAKE_SCREEN), meeting(Situation.UNCERTAIN));
    }

    private static Alert meeting(Situation situation) {
        return AlertPolicy.choose(situation, 9, -30, true, true);
    }

    @Test
    public void onlyAPocketWithItsScreenOffWaitsToRing() {
        Alert inside = AlertPolicy.choose(Situation.INSIDE, 0, UNKNOWN, true, false);
        assertTrue(AlertPolicy.soundWaits(Situation.INSIDE, inside, false));
        assertFalse(AlertPolicy.soundWaits(Situation.INSIDE, inside, true));
        assertFalse(AlertPolicy.soundWaits(Situation.INSIDE, inside.using(AlertPolicy.SOUND), false));
        assertFalse(AlertPolicy.soundWaits(Situation.INSIDE, meeting(Situation.INSIDE), false));
        assertFalse(AlertPolicy.soundWaits(Situation.OUTSIDE,
                AlertPolicy.choose(Situation.OUTSIDE, 0, UNKNOWN, true, false), false));
    }

    @Test
    public void methodsTurnedOffAreDropped() {
        Alert full = new Alert(0.6, 0.3, Visual.WAKE_SCREEN);
        assertEquals(full, full.using(AlertPolicy.ALL_METHODS));
        assertEquals(new Alert(0, 0, Visual.WAKE_SCREEN), full.using(AlertPolicy.SCREEN));
        assertEquals(new Alert(0.6, 0, Visual.BANNER), full.using(AlertPolicy.VIBRATION));
        assertEquals(new Alert(0, 0.3, Visual.BANNER), full.using(AlertPolicy.SOUND));
        assertEquals(new Alert(0, 0, Visual.NONE), new Alert(0.6, 0, Visual.NONE).using(0));
    }

    @Test
    public void phoneSettingsLimitEveryAlert() {
        Alert loud = new Alert(0.6, 1, Visual.WAKE_SCREEN);
        assertEquals(new Alert(0, 0, Visual.BANNER), loud.limitedBy(true, false, false));
        assertEquals(new Alert(0, 0, Visual.WAKE_SCREEN), loud.limitedBy(false, true, false));
        assertEquals(new Alert(0.6, 0, Visual.WAKE_SCREEN), loud.limitedBy(false, false, true));
        assertEquals(loud, loud.limitedBy(false, false, false));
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
