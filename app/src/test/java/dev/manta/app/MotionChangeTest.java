package dev.manta.app;

import org.junit.Test;

import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public final class MotionChangeTest {
    private static final long STEP_NS = 20_000_000;
    private MotionChange motion = new MotionChange();
    private long now = 1;

    /** Shakes the phone along its screen, 2 steps a second, while gravity points where given. */
    private String move(double seconds, double shake, float gravityY, float gravityZ) {
        String change = null;
        for (long end = now + (long) (seconds * 1e9); now < end; now += STEP_NS) {
            float x = (float) (shake * Math.sqrt(2) * Math.sin(now / 1e9 * 4 * Math.PI));
            String found = motion.add(now, new float[]{x, gravityY, gravityZ});
            change = change == null ? found : change;
        }
        return change;
    }

    private void vibrateAfter(double shake) {
        motion = new MotionChange();
        assertNull(move(1, shake, 0, 9.8f));
        motion.vibrationStarts(now);
        assertNull(move(MotionChange.BLIND_MS / 1e3, 10, 9.8f, 0)); // The vibration itself.
    }

    @Test
    public void sameMovementIsNoReaction() {
        vibrateAfter(0.01);
        assertNull(move(4, 0.01, 0, 9.8f));
        vibrateAfter(3);
        assertNull(move(4, 4, 0, 9.8f));
    }

    @Test
    public void noticesTurning() {
        vibrateAfter(3);
        assertEquals("turned", move(3, 3, 9.8f, 0));
    }

    @Test
    public void noticesATouchOnlyIfThePhoneLayStill() {
        vibrateAfter(0.01);
        assertEquals("moved", move(3, 0.5, 0, 9.8f));
        vibrateAfter(0.1);
        assertNull(move(3, 0.5, 0, 9.8f));
        assertEquals("moved", move(3, 2, 0, 9.8f));
    }

    @Test
    public void noticesStoppingAfterAWalk() {
        vibrateAfter(3);
        assertEquals("stopped", move(3, 0.1, 0, 9.8f));
    }

    @Test
    public void evidenceEndsWithWhatChanged() {
        vibrateAfter(0.01);
        move(1.5, 0.01, 0, 9.8f);
        assertEquals("moved", motion.add(now, new float[]{20, 0, 9.8f}));
        List<?> trace = (List<?>) motion.evidence().get("trace");
        double movement = (Double) ((List<?>) trace.get(trace.size() - 1)).get(1);
        assertTrue(movement > (Double) motion.evidence().get("movedLimit"));
    }

    @Test
    public void saysNothingWithoutSamplesFromBefore() {
        motion.vibrationStarts(now);
        assertNull(move(5, 5, 9.8f, 0));
    }
}
