package dev.manta.collector;

import org.junit.Test;

import java.util.Arrays;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public final class AudioSpectrumTest {
    @Test
    public void putsKnownTonesInTheirBands() {
        AudioSpectrum spectrum = new AudioSpectrum();

        AudioSpectrum.Bands low = spectrum.analyze(tones(250));
        assertEquals(-15.0515, low.lowDbfs(), 0.01);
        assertTrue(low.midDbfs() < -70);
        assertTrue(low.highDbfs() < -70);

        AudioSpectrum.Bands mid = spectrum.analyze(tones(1_000));
        assertTrue(mid.lowDbfs() < -70);
        assertEquals(-15.0515, mid.midDbfs(), 0.01);
        assertTrue(mid.highDbfs() < -70);

        AudioSpectrum.Bands high = spectrum.analyze(tones(4_000));
        assertTrue(high.lowDbfs() < -70);
        assertTrue(high.midDbfs() < -70);
        assertEquals(-15.0515, high.highDbfs(), 0.01);
    }

    @Test
    public void separatesMixedTonesAndResetsTheBuffersForSilence() {
        AudioSpectrum spectrum = new AudioSpectrum();

        AudioSpectrum.Bands mixed = spectrum.analyze(tones(250, 4_000));
        assertEquals(-15.0515, mixed.lowDbfs(), 0.01);
        assertTrue(mixed.midDbfs() < -70);
        assertEquals(-15.0515, mixed.highDbfs(), 0.01);
        assertEquals(new AudioSpectrum.Bands(-96, -96, -96),
                spectrum.analyze(tones()));
    }

    @Test
    public void removesConstantOffsetBeforeMeasuringBands() {
        short[] samples = new short[AudioSpectrum.SAMPLE_RATE];
        Arrays.fill(samples, (short) 2_000);

        assertEquals(new AudioSpectrum.Bands(-96, -96, -96),
                new AudioSpectrum().analyze(samples));
    }

    @Test
    public void measuresAudibleSoundInTheUltrasoundRecording() {
        short[] samples = new short[UltrasoundProbe.BLOCK_SAMPLES];
        for (int i = 0; i < samples.length; i++) {
            double angle = 2 * Math.PI * i / UltrasoundProbe.SAMPLE_RATE;
            samples[i] = (short) Math.round(8192 * Math.sin(1_000 * angle) + 8192 * Math.sin(21_000 * angle));
        }
        AudioSpectrum.Bands bands =
                new AudioSpectrum(UltrasoundProbe.SAMPLE_RATE, samples.length).analyze(samples);

        assertTrue(bands.lowDbfs() < -70);
        assertEquals(-15.0515, bands.midDbfs(), 0.01);
        assertTrue(bands.highDbfs() < -70);
        assertEquals(-15.0515, bands.totalDbfs(), 0.01);
    }

    @Test
    public void measuresTheMotorInAShortWindow() {
        short[] samples = Arrays.copyOf(tones(150), AudioSpectrum.SAMPLE_RATE / 10);
        AudioSpectrum.Bands bands =
                new AudioSpectrum(AudioSpectrum.SAMPLE_RATE, samples.length).analyze(samples);

        assertEquals(-15.0515, bands.lowDbfs(), 0.01);
        assertTrue(bands.midDbfs() < -70);
        assertTrue(bands.highDbfs() < -70);
    }

    private static short[] tones(int... frequencies) {
        short[] samples = new short[AudioSpectrum.SAMPLE_RATE];
        for (int i = 0; i < samples.length; i++) {
            double sample = 0;
            for (int frequency : frequencies) {
                sample += 8192 * Math.sin(2 * Math.PI * frequency * i / samples.length);
            }
            samples[i] = (short) Math.round(sample);
        }
        return samples;
    }
}
