package dev.manta.app;

import org.junit.Test;

import dev.manta.app.AlertPolicy.Alert;
import dev.manta.app.AlertPolicy.Mode;
import dev.manta.app.AlertPolicy.Situation;
import dev.manta.app.AlertPolicy.Visual;

import static org.junit.Assert.assertEquals;

public final class AlertPolicyTest {
    @Test
    public void automaticModeFollowsTheAlertTable() {
        check(Situation.LOOKING, new Alert(0, 0, Visual.BANNER));
        check(Situation.ON_BODY, new Alert(2, 0, Visual.NONE));
        check(Situation.AWAY_FROM_BODY, new Alert(0, 1, Visual.WAKE_SCREEN));
        check(Situation.UNCERTAIN, new Alert(2, 0, Visual.BANNER));
    }

    private static void check(Situation situation, Alert expected) {
        assertEquals(expected, AlertPolicy.choose(Mode.AUTO, Mode.VIBRATE, situation, false));
    }

    @Test
    public void meetingsAllowNoSoundAndOnlyWeakVibration() {
        assertEquals(new Alert(0, 0, Visual.BANNER), meeting(Situation.LOOKING));
        assertEquals(new Alert(1, 0, Visual.NONE), meeting(Situation.ON_BODY));
        assertEquals(new Alert(0, 0, Visual.WAKE_SCREEN), meeting(Situation.AWAY_FROM_BODY));
        assertEquals(new Alert(1, 0, Visual.BANNER), meeting(Situation.UNCERTAIN));
        assertEquals(new Alert(2, 2, Visual.BANNER),
                AlertPolicy.choose(Mode.SOUND_AND_VIBRATE, Mode.VISUAL, Situation.ON_BODY, true));
    }

    private static Alert meeting(Situation situation) {
        return AlertPolicy.choose(Mode.AUTO, Mode.SOUND_AND_VIBRATE, situation, true);
    }

    @Test
    public void manualModeOverridesTheSituation() {
        assertEquals(new Alert(0, 0, Visual.BANNER),
                AlertPolicy.choose(Mode.VISUAL, Mode.SOUND_AND_VIBRATE, Situation.ON_BODY, false));
    }

    @Test
    public void uncertainSituationUsesTheChosenFallback() {
        assertEquals(new Alert(0, 0, Visual.BANNER),
                AlertPolicy.choose(Mode.AUTO, Mode.VISUAL, Situation.UNCERTAIN, false));
        assertEquals(new Alert(2, 2, Visual.BANNER),
                AlertPolicy.choose(Mode.AUTO, Mode.SOUND_AND_VIBRATE, Situation.UNCERTAIN, false));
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
