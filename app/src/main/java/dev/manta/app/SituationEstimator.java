package dev.manta.app;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.TimeUnit;

/** Keeps the latest sensor readings for the CNN and AlertPolicy. */
final class SituationEstimator {
    private static final long WINDOW_NS = TimeUnit.SECONDS.toNanos(4);
    private static final double DARK_LUX = 5;
    // The first readings arrive a moment after sensing starts.
    private static final long LATE_NS = TimeUnit.MILLISECONDS.toNanos(100);

    private record Sample(long timeNs, float[] values) {}

    private final ArrayDeque<Sample> acceleration = new ArrayDeque<>();
    private final ArrayDeque<Sample> rotation = new ArrayDeque<>();
    // Light reports only changes, so the latest value stays valid between events.
    private double lux = Double.NaN;
    private double facing = Double.NaN;

    void addAcceleration(long timeNs, float[] values) {
        add(acceleration, timeNs, values);
    }

    void addRotation(long timeNs, float[] values) {
        add(rotation, timeNs, values);
    }

    void setLight(float value) {
        lux = value;
    }

    void setGravity(float[] values) {
        facing = values[2] / 9.81; // As in manta_compare.py.
    }

    /** From 1 when the screen faces straight up to -1 when it faces straight down. NaN without a reading. */
    double facing() {
        return facing;
    }

    /** True also when there is no light reading, so that the screen wakes. */
    boolean dark() {
        return !(lux > DARK_LUX);
    }

    /** NaN without samples, like rotationRms() and lux(). */
    double accelerationRms() {
        return Math.sqrt(mean(acceleration));
    }

    double rotationRms() {
        return Math.sqrt(mean(rotation));
    }

    double lux() {
        return lux;
    }

    /**
     * Acceleration x, y, z and rotation x, y, z of the last seconds at an even rate, as the CNN was trained on.
     * Null until there are readings for the whole time.
     */
    float[][] motion(int seconds, int rateHz, long nowNs) {
        long startNs = nowNs - TimeUnit.SECONDS.toNanos(seconds);
        float[][] motion = new float[6][seconds * rateHz];
        return resample(acceleration, startNs, rateHz, motion, 0) && resample(rotation, startNs, rateHz, motion, 3)
                ? motion : null;
    }

    private static boolean resample(ArrayDeque<Sample> samples, long startNs, int rateHz, float[][] motion, int axis) {
        List<Sample> recent = new ArrayList<>(samples);
        int length = motion[0].length;
        if (recent.isEmpty() || recent.get(0).timeNs() > startNs + LATE_NS
                || recent.stream().filter(sample -> sample.timeNs() >= startNs).count() < length / 2) {
            return false;
        }
        int next = 0;
        for (int i = 0; i < length; i++) {
            long timeNs = startNs + i * TimeUnit.SECONDS.toNanos(1) / rateHz;
            while (next < recent.size() && recent.get(next).timeNs() < timeNs) {
                next++;
            }
            Sample after = recent.get(Math.min(next, recent.size() - 1));
            Sample before = recent.get(Math.max(next - 1, 0));
            double span = after.timeNs() - before.timeNs();
            double weight = span <= 0 ? 0 : Math.min(1, Math.max(0, (timeNs - before.timeNs()) / span));
            for (int k = 0; k < 3; k++) {
                motion[axis + k][i] = (float) (before.values()[k] + weight * (after.values()[k] - before.values()[k]));
            }
        }
        return true;
    }

    /** For checking the sensors on a device. */
    String readings() {
        return String.format(Locale.ROOT, "acc %.3f m/s² · gyro %.4f rad/s · light %.0f lx",
                accelerationRms(), rotationRms(), lux);
    }

    private static void add(ArrayDeque<Sample> samples, long timeNs, float[] values) {
        samples.add(new Sample(timeNs, values.clone())); // Android reuses the array.
        trim(samples, timeNs);
    }

    private static void trim(ArrayDeque<Sample> samples, long nowNs) {
        while (!samples.isEmpty() && samples.peek().timeNs() < nowNs - WINDOW_NS) {
            samples.remove();
        }
    }

    private static double mean(ArrayDeque<Sample> samples) {
        return samples.stream().mapToDouble(sample -> squaredLength(sample.values())).average().orElse(Double.NaN);
    }

    private static double squaredLength(float[] values) {
        return values[0] * values[0] + values[1] * values[1] + values[2] * values[2];
    }
}
