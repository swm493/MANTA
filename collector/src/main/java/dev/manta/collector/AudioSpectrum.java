package dev.manta.collector;

import java.util.Arrays;

final class AudioSpectrum {
    static final int SAMPLE_RATE = 16_000;
    static final double FULL_SCALE = 32768.0;
    private static final int FFT_SIZE = 16_384;
    private static final int MID_START = 500 * FFT_SIZE / SAMPLE_RATE;
    private static final int HIGH_START = 2_000 * FFT_SIZE / SAMPLE_RATE;
    private static final int NYQUIST = FFT_SIZE / 2;

    record Bands(double lowDbfs, double midDbfs, double highDbfs, double highFraction) {}

    private final double[] window = new double[SAMPLE_RATE];
    private final double[] cosine = new double[NYQUIST];
    private final double[] sine = new double[NYQUIST];
    private final double[] real = new double[FFT_SIZE];
    private final double[] imaginary = new double[FFT_SIZE];
    private final double powerScale;

    AudioSpectrum() {
        double windowPower = 0;
        for (int i = 0; i < window.length; i++) {
            window[i] = 0.5 - 0.5 * Math.cos(2 * Math.PI * i / (window.length - 1));
            windowPower += window[i] * window[i];
        }
        // Normalize for both the Hann window and FFT so band power is relative to full-scale PCM.
        powerScale = 1.0 / (windowPower * FFT_SIZE * FULL_SCALE * FULL_SCALE);
        for (int i = 0; i < cosine.length; i++) {
            double angle = -2 * Math.PI * i / FFT_SIZE;
            cosine[i] = Math.cos(angle);
            sine[i] = Math.sin(angle);
        }
    }

    Bands analyze(short[] samples) {
        long sum = 0;
        for (short sample : samples) {
            sum += sample;
        }
        double mean = (double) sum / samples.length;
        Arrays.fill(imaginary, 0);
        for (int i = 0; i < window.length; i++) {
            real[i] = (samples[i] - mean) * window[i];
        }
        Arrays.fill(real, window.length, FFT_SIZE, 0);
        transform();

        double low = bandPower(1, MID_START);
        double mid = bandPower(MID_START, HIGH_START);
        double high = bandPower(HIGH_START, NYQUIST + 1);
        double total = low + mid + high;
        return new Bands(dbfs(low), dbfs(mid), dbfs(high), total > 0 ? high / total : 0);
    }

    static double dbfs(double relativePower) {
        return Math.max(-96.0, 10 * Math.log10(relativePower));
    }

    private double bandPower(int from, int to) {
        double power = 0;
        for (int bin = from; bin < to; bin++) {
            double magnitudeSquared = real[bin] * real[bin] + imaginary[bin] * imaginary[bin];
            power += bin == NYQUIST ? magnitudeSquared : 2 * magnitudeSquared;
        }
        return power * powerScale;
    }

    private void transform() {
        for (int i = 1, reversed = 0; i < FFT_SIZE; i++) {
            int bit = FFT_SIZE / 2;
            while ((reversed & bit) != 0) {
                reversed ^= bit;
                bit >>= 1;
            }
            reversed ^= bit;
            if (i < reversed) {
                double sample = real[i];
                real[i] = real[reversed];
                real[reversed] = sample;
            }
        }

        for (int width = 2; width <= FFT_SIZE; width *= 2) {
            int half = width / 2;
            int stride = FFT_SIZE / width;
            for (int start = 0; start < FFT_SIZE; start += width) {
                for (int offset = 0; offset < half; offset++) {
                    int left = start + offset;
                    int right = left + half;
                    int angle = offset * stride;
                    double rotatedReal = real[right] * cosine[angle] - imaginary[right] * sine[angle];
                    double rotatedImaginary = real[right] * sine[angle] + imaginary[right] * cosine[angle];
                    real[right] = real[left] - rotatedReal;
                    imaginary[right] = imaginary[left] - rotatedImaginary;
                    real[left] += rotatedReal;
                    imaginary[left] += rotatedImaginary;
                }
            }
        }
    }
}
