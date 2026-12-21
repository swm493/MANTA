package dev.manta.collector;

import java.util.Arrays;

/**
 * How the sweep fades after it reaches the microphone. A matched filter turns the 200 ms sweep into a short pulse,
 * so the sound straight from the speaker and the echoes that follow it come apart in time, as in EchoTag
 * (Tung and Shin, MobiCom 2015). The level is kept for every 0.25 ms around that pulse.
 */
final class EchoProfile {
    static final int STEP = UltrasoundProbe.SAMPLE_RATE / 4_000;
    static final int BEFORE = 4;
    static final int AFTER = 80;
    /** Arrival time, then one level for each step. */
    static final int VALUES = 1 + BEFORE + AFTER;

    private final int validLags;
    private final double[] filterReal;
    private final double[] filterImaginary;
    private final double[] cosine;
    private final double[] sine;
    private final double[] real;
    private final double[] imaginary;

    EchoProfile(short[] sweep, int blockLength) {
        // Only arrivals whose whole sweep lies inside the block give a full pulse.
        validLags = blockLength - sweep.length + 1;
        int size = Integer.highestOneBit(blockLength + sweep.length - 1) * 2;
        cosine = new double[size / 2];
        sine = new double[size / 2];
        for (int i = 0; i < cosine.length; i++) {
            cosine[i] = Math.cos(-2 * Math.PI * i / size);
            sine[i] = Math.sin(-2 * Math.PI * i / size);
        }
        real = new double[size];
        imaginary = new double[size];
        // The window lowers the side lobes the sweep leaves around its own pulse, which would hide weak echoes.
        for (int i = 0; i < sweep.length; i++) {
            real[i] = sweep[i] * (0.5 - 0.5 * Math.cos(2 * Math.PI * i / (sweep.length - 1)));
        }
        AudioSpectrum.transform(real, imaginary, cosine, sine);
        // Conjugate for correlation, and keep only positive frequencies so the result's magnitude is the envelope.
        filterReal = new double[size];
        filterImaginary = new double[size];
        for (int bin = 1; bin < size / 2; bin++) {
            filterReal[bin] = 2 * real[bin];
            filterImaginary[bin] = -2 * imaginary[bin];
        }
    }

    /**
     * Milliseconds from the start of the block to the arrival of the sweep, then the level in dB relative to the
     * arrival for each 0.25 ms from 1 ms before it to 20 ms after it. The levels are NaN when the arrival is too
     * close to either end of the block to measure them.
     */
    double[] measure(short[] block) {
        Arrays.fill(real, 0);
        Arrays.fill(imaginary, 0);
        for (int i = 0; i < block.length; i++) {
            real[i] = block[i];
        }
        AudioSpectrum.transform(real, imaginary, cosine, sine);
        for (int bin = 0; bin < real.length; bin++) {
            double productReal = real[bin] * filterReal[bin] - imaginary[bin] * filterImaginary[bin];
            double productImaginary = real[bin] * filterImaginary[bin] + imaginary[bin] * filterReal[bin];
            // Conjugating before a forward transform inverts it, up to a scale the relative levels do not need.
            real[bin] = productReal;
            imaginary[bin] = -productImaginary;
        }
        AudioSpectrum.transform(real, imaginary, cosine, sine);

        int arrival = 0;
        double peak = -1;
        for (int lag = 0; lag < validLags; lag++) {
            double power = real[lag] * real[lag] + imaginary[lag] * imaginary[lag];
            if (power > peak) {
                peak = power;
                arrival = lag;
            }
        }
        double[] result = new double[VALUES];
        result[0] = arrival * 1000.0 / UltrasoundProbe.SAMPLE_RATE;
        int first = arrival - BEFORE * STEP;
        if (first < 0 || arrival + AFTER * STEP > validLags || peak <= 0) {
            Arrays.fill(result, 1, VALUES, Double.NaN);
            return result;
        }
        for (int step = 0; step < BEFORE + AFTER; step++) {
            double power = 0;
            for (int lag = first + step * STEP; lag < first + (step + 1) * STEP; lag++) {
                power += real[lag] * real[lag] + imaginary[lag] * imaginary[lag];
            }
            result[1 + step] = 10 * Math.log10(Math.max(power / STEP / peak, 1e-16));
        }
        return result;
    }

    static String format(double[] values) {
        StringBuilder text = new StringBuilder();
        for (double value : values) {
            text.append(' ').append(Double.isNaN(value) ? "NaN" : String.format(java.util.Locale.ROOT, "%.2f", value));
        }
        return text.toString();
    }
}
