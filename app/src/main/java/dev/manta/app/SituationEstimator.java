package dev.manta.app;

import java.util.ArrayDeque;
import java.util.Locale;
import java.util.concurrent.TimeUnit;

import dev.manta.app.AlertPolicy.Situation;

/** Thresholds come from ten recordings and have not been validated on new data. */
final class SituationEstimator {
    static final long WINDOW_NS = TimeUnit.SECONDS.toNanos(4);
    // Half of the samples expected at the requested 50 Hz.
    static final int MIN_SAMPLES = 100;
    private static final double MOVING_ACCELERATION = 1.5;
    private static final double SHAKING_ROTATION = 3.5;
    // Some phones on a desk and some still pockets both read between these two, so neither answer is safe there.
    private static final double RESTING_ROTATION = 0.0015;
    private static final double HELD_ROTATION = 0.005;
    private static final double DARK_LUX = 5;

    private record Sample(long timeNs, double value) {}

    private final ArrayDeque<Sample> acceleration = new ArrayDeque<>();
    private final ArrayDeque<Sample> rotation = new ArrayDeque<>();
    // Light reports only changes, so the latest value stays valid between events.
    private double lux = Double.NaN;

    void addAcceleration(long timeNs, float[] values) {
        add(acceleration, timeNs, squaredLength(values));
    }

    void addRotation(long timeNs, float[] values) {
        add(rotation, timeNs, squaredLength(values));
    }

    void setLight(float value) {
        lux = value;
    }

    /** Whether light shows the phone is not in a pocket or bag. False means unknown: the room may be dark. */
    boolean inTheOpen() {
        return lux > DARK_LUX;
    }

    /** False also when there is no light reading. */
    boolean dark() {
        return lux <= DARK_LUX;
    }

    /** Whether the samples behind the last estimate show walking or similar movement. */
    boolean moving() {
        return Math.sqrt(mean(acceleration)) >= MOVING_ACCELERATION;
    }

    Situation estimate(long nowNs) {
        trim(acceleration, nowNs);
        trim(rotation, nowNs);
        if (acceleration.size() < MIN_SAMPLES || rotation.size() < MIN_SAMPLES) {
            return Situation.UNCERTAIN;
        }
        double rotationRms = Math.sqrt(mean(rotation));
        if (moving()) {
            return rotationRms < SHAKING_ROTATION ? Situation.ON_BODY : Situation.UNCERTAIN;
        }
        if (rotationRms < RESTING_ROTATION) {
            return Situation.AWAY_FROM_BODY;
        }
        return rotationRms < HELD_ROTATION ? Situation.UNCERTAIN : Situation.ON_BODY;
    }

    /** Readings behind the last estimate, for checking thresholds on a device. */
    String readings() {
        return String.format(Locale.ROOT, "acc %.3f m/s² · gyro %.4f rad/s · light %.0f lx",
                Math.sqrt(mean(acceleration)), Math.sqrt(mean(rotation)), lux);
    }

    private static void add(ArrayDeque<Sample> samples, long timeNs, double value) {
        samples.add(new Sample(timeNs, value));
        trim(samples, timeNs);
    }

    private static void trim(ArrayDeque<Sample> samples, long nowNs) {
        while (!samples.isEmpty() && samples.peek().timeNs() < nowNs - WINDOW_NS) {
            samples.remove();
        }
    }

    private static double mean(ArrayDeque<Sample> samples) {
        return samples.stream().mapToDouble(Sample::value).average().orElse(Double.NaN);
    }

    private static double squaredLength(float[] values) {
        return values[0] * values[0] + values[1] * values[1] + values[2] * values[2];
    }
}
