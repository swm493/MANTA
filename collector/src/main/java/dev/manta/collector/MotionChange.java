package dev.manta.collector;

import java.util.ArrayDeque;
import java.util.Locale;

/**
 * Notices when the phone starts to move differently than just before the vibration. Takes raw acceleration, gravity
 * included. The thresholds come from recordings in which nobody reacted (docs/alert-rules.md, 2026-12-23).
 * A copy of MotionChange in the app, so that a recording is judged as the app would. Change both together.
 */
final class MotionChange {
    static final long BEFORE_MS = 1_000;
    // The vibration takes 1.15 s and shakes the phone itself.
    static final long BLIND_MS = 1_400;
    private static final long WINDOW_NS = 1_000_000_000L;
    // Half of the samples expected at 50 Hz.
    private static final int MIN_SAMPLES = 25;
    private static final double TURNED_DEGREES = 30;
    // All movement below is the standard deviation of the acceleration, in m/s².
    private static final double MOVED_RATIO = 4;
    private static final double MOVED = 1;
    // Nobody holds or wears a phone this still, so a touch is enough.
    private static final double LYING_STILL = 0.02;
    private static final double TOUCHED = 0.2;
    private static final double WALKING = 1.5;
    private static final double STOPPED_RATIO = 0.25;

    private record Sample(long timeNs, float x, float y, float z) {}

    private record Motion(double x, double y, double z, double movement) {}

    private final ArrayDeque<Sample> samples = new ArrayDeque<>();
    private Motion before;
    private double mostMovement;
    private double mostDegrees;
    private long checkedFromNs;

    /** Call as the vibration starts. Until then the samples describe the phone as it was. */
    void vibrationStarts(long timeNs) {
        before = samples.size() < MIN_SAMPLES ? null : motion();
        checkedFromNs = timeNs + BLIND_MS * 1_000_000;
        samples.clear();
    }

    /** Returns turned, moved or stopped, as the demo page knows them, or null while nothing has changed. */
    String add(long timeNs, float[] values) {
        if (timeNs < checkedFromNs) {
            return null;
        }
        samples.add(new Sample(timeNs, values[0], values[1], values[2]));
        boolean full = false;
        while (samples.peek().timeNs() <= timeNs - WINDOW_NS) {
            samples.remove();
            full = true;
        }
        if (before == null || !full || samples.size() < MIN_SAMPLES) {
            return null;
        }
        Motion now = motion();
        double degrees = degreesBetween(before, now);
        mostMovement = Math.max(mostMovement, now.movement);
        mostDegrees = Math.max(mostDegrees, degrees);
        if (degrees > TURNED_DEGREES) {
            return "turned";
        }
        if (now.movement > (before.movement < LYING_STILL ? TOUCHED : Math.max(MOVED_RATIO * before.movement, MOVED))) {
            return "moved";
        }
        return before.movement > WALKING && now.movement < STOPPED_RATIO * before.movement ? "stopped" : null;
    }

    /** The measurements so far, for checking the thresholds on a device. */
    String readings() {
        return before == null ? "no samples before the vibration" : String.format(Locale.ROOT,
                "movement %.3f before, up to %.3f m/s² after, turned %.1f°", before.movement, mostMovement, mostDegrees);
    }

    private Motion motion() {
        double x = 0;
        double y = 0;
        double z = 0;
        for (Sample sample : samples) {
            x += sample.x / samples.size();
            y += sample.y / samples.size();
            z += sample.z / samples.size();
        }
        double variance = 0;
        for (Sample sample : samples) {
            variance += (Math.pow(sample.x - x, 2) + Math.pow(sample.y - y, 2) + Math.pow(sample.z - z, 2))
                    / samples.size();
        }
        return new Motion(x, y, z, Math.sqrt(variance));
    }

    private static double degreesBetween(Motion a, Motion b) {
        double cosine = (a.x * b.x + a.y * b.y + a.z * b.z)
                / Math.sqrt((a.x * a.x + a.y * a.y + a.z * a.z) * (b.x * b.x + b.y * b.y + b.z * b.z));
        return Math.toDegrees(Math.acos(Math.max(-1, Math.min(1, cosine))));
    }
}
