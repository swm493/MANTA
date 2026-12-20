package dev.manta.app;

import org.junit.Test;

import dev.manta.app.AlertPolicy.Alert;
import dev.manta.app.AlertPolicy.Situation;
import dev.manta.app.AlertPolicy.Visual;

import static org.junit.Assert.assertEquals;

public final class AlertPolicyTest {
    @Test
    public void automaticModeFollowsTheAlertTable() {
        for (boolean moving : new boolean[]{false, true}) {
            for (boolean dark : new boolean[]{false, true}) {
                check(Situation.LOOKING, moving, dark, new Alert(0, 0, Visual.BANNER));
                check(Situation.ON_BODY, moving, dark, new Alert(moving ? 3 : 1, 0, Visual.NONE));
                check(Situation.AWAY_FROM_BODY, moving, dark,
                        new Alert(2, 1, dark ? Visual.WAKE_SCREEN : Visual.NONE));
                check(Situation.UNCERTAIN, moving, dark, new Alert(2, 1, Visual.WAKE_SCREEN));
            }
        }
    }

    private static void check(Situation situation, boolean moving, boolean dark, Alert expected) {
        assertEquals(expected, AlertPolicy.choose(situation, moving, dark, false));
    }

    @Test
    public void meetingsAllowNoSoundAndOnlyWeakVibration() {
        assertEquals(new Alert(0, 0, Visual.BANNER), meeting(Situation.LOOKING));
        assertEquals(new Alert(1, 0, Visual.NONE), meeting(Situation.ON_BODY));
        assertEquals(new Alert(1, 0, Visual.WAKE_SCREEN), meeting(Situation.AWAY_FROM_BODY));
        assertEquals(new Alert(1, 0, Visual.WAKE_SCREEN), meeting(Situation.UNCERTAIN));
    }

    private static Alert meeting(Situation situation) {
        return AlertPolicy.choose(situation, true, true, true);
    }

    @Test
    public void methodsTurnedOffAreDropped() {
        Alert full = new Alert(2, 1, Visual.WAKE_SCREEN);
        assertEquals(full, full.using(AlertPolicy.ALL_METHODS));
        assertEquals(new Alert(0, 0, Visual.WAKE_SCREEN), full.using(AlertPolicy.SCREEN));
        assertEquals(new Alert(2, 0, Visual.BANNER), full.using(AlertPolicy.VIBRATION));
        assertEquals(new Alert(0, 1, Visual.BANNER), full.using(AlertPolicy.SOUND));
        assertEquals(new Alert(0, 0, Visual.NONE), new Alert(2, 0, Visual.NONE).using(0));
    }

    @Test
    public void phoneSettingsLimitEveryAlert() {
        Alert loud = new Alert(2, 2, Visual.WAKE_SCREEN);
        assertEquals(new Alert(0, 0, Visual.BANNER), loud.limitedBy(true, false, false));
        assertEquals(new Alert(0, 0, Visual.WAKE_SCREEN), loud.limitedBy(false, true, false));
        assertEquals(new Alert(2, 0, Visual.WAKE_SCREEN), loud.limitedBy(false, false, true));
        assertEquals(loud, loud.limitedBy(false, false, false));
    }
}
