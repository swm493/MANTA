package dev.manta.collector;

import java.util.Arrays;

final class AudioSpectrum {
    static final int SAMPLE_RATE = 16_000;
    static final double FULL_SCALE = 32768.0;

    record Bands(double lowDbfs, double midDbfs, double highDbfs) {
        /** Level of all three bands together, so sound above 8 kHz, such as ultrasound, is left out. */
        double totalDbfs() {
            return dbfs(Math.pow(10, lowDbfs / 10) + Math.pow(10, midDbfs / 10) + Math.pow(10, highDbfs / 10));
        }
    }

    private final int fftSize;
    private final int nyquist;
    private final int midStart;
    private final int highStart;
    private final int highEnd;
    private final double[] window;
    private final double[] cosine;
    private final double[] sine;
    private final double[] real;
    private final double[] imaginary;
    private final double powerScale;

    AudioSpectrum() {
        this(SAMPLE_RATE, SAMPLE_RATE);
    }

    AudioSpectrum(int sampleRate, int length) {
        fftSize = Integer.highestOneBit(length - 1) * 2;
        nyquist = fftSize / 2;
        midStart = bin(500, sampleRate);
        highStart = bin(2_000, sampleRate);
        highEnd = bin(8_000, sampleRate);
        window = new double[length];
        cosine = new double[nyquist];
        sine = new double[nyquist];
        real = new double[fftSize];
        imaginary = new double[fftSize];
        double windowPower = 0;
        for (int i = 0; i < window.length; i++) {
            window[i] = 0.5 - 0.5 * Math.cos(2 * Math.PI * i / (window.length - 1));
            windowPower += window[i] * window[i];
        }
        // Normalize for both the Hann window and FFT so band power is relative to full-scale PCM.
        powerScale = 1.0 / (windowPower * fftSize * FULL_SCALE * FULL_SCALE);
        for (int i = 0; i < cosine.length; i++) {
            double angle = -2 * Math.PI * i / fftSize;
            cosine[i] = Math.cos(angle);
            sine[i] = Math.sin(angle);
        }
    }

    private int bin(int frequency, int sampleRate) {
        return (int) ((long) frequency * fftSize / sampleRate);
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
        Arrays.fill(real, window.length, fftSize, 0);
        transform(real, imaginary, cosine, sine);

        double low = bandPower(1, midStart);
        double mid = bandPower(midStart, highStart);
        double high = bandPower(highStart, highEnd + 1);
        return new Bands(dbfs(low), dbfs(mid), dbfs(high));
    }

    static double dbfs(double relativePower) {
        return Math.max(-96.0, 10 * Math.log10(relativePower));
    }

    private double bandPower(int from, int to) {
        double power = 0;
        for (int bin = from; bin < to; bin++) {
            double magnitudeSquared = real[bin] * real[bin] + imaginary[bin] * imaginary[bin];
            power += bin == nyquist ? magnitudeSquared : 2 * magnitudeSquared;
        }
        return power * powerScale;
    }

    /** In-place radix-2 FFT. cosine and sine hold the twiddles cos/sin(-2 pi i / length) for i below length / 2. */
    static void transform(double[] real, double[] imaginary, double[] cosine, double[] sine) {
        int fftSize = real.length;
        for (int i = 1, reversed = 0; i < fftSize; i++) {
            int bit = fftSize / 2;
            while ((reversed & bit) != 0) {
                reversed ^= bit;
                bit >>= 1;
            }
            reversed ^= bit;
            if (i < reversed) {
                double sample = real[i];
                real[i] = real[reversed];
                real[reversed] = sample;
                sample = imaginary[i];
                imaginary[i] = imaginary[reversed];
                imaginary[reversed] = sample;
            }
        }

        for (int width = 2; width <= fftSize; width *= 2) {
            int half = width / 2;
            int stride = fftSize / width;
            for (int start = 0; start < fftSize; start += width) {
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
