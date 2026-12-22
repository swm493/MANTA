package dev.manta.app;

import org.junit.Test;

import dev.manta.app.AlertPolicy.Alert;

import static org.junit.Assert.assertEquals;

public final class AlertPolicyTest {
    @Test
    public void everyPlaceGetsTheSameAlert() {
        assertEquals(new Alert(1, true), AlertPolicy.choose(false, false));
        assertEquals(new Alert(0.3, false), AlertPolicy.choose(false, true));
        assertEquals(new Alert(0, false), AlertPolicy.choose(true, false));
        assertEquals(new Alert(0, false), AlertPolicy.choose(true, true));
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
}
