package dev.manta.collector;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public final class UltrasoundProbeTest {
    @Test
    public void sweepFillsEveryBandWhereverItLandsInTheBlock() {
        for (int delay : new int[]{0, 5_000, 14_000}) {
            double[] bands = UltrasoundProbe.bandPowers(blockWithSweep(delay));
            assertEquals(UltrasoundProbe.BANDS, bands.length);
            for (int band = 0; band < bands.length; band++) {
                // Nearly full amplitude for 200 ms of a 500 ms block, shared by ten bands.
                // The fades and the sweep limits take 2 to 7 dB out of the first and last bands.
                boolean edge = band == 0 || band == bands.length - 1;
                assertEquals(edge ? -21 : -17, 10 * Math.log10(bands[band]), edge ? 5 : 2);
            }
        }
    }

    @Test
    public void sweepHasNoAudibleClick() {
        short[] sweep = UltrasoundProbe.sweep();
        for (int start = 0; start + UltrasoundProbe.FRAME <= sweep.length; start += UltrasoundProbe.FRAME) {
            for (int frequency = 1_000; frequency <= 18_000; frequency += 1_000) {
                assertTrue(UltrasoundProbe.tonePower(sweep, start, frequency) < 1e-8);
            }
        }
        assertEquals(0, sweep[0]);
        assertEquals(0, sweep[sweep.length - 1]);
    }

    @Test
    public void ignoresAudibleSoundAndReportsRiseOverBackground() {
        short[] voice = new short[UltrasoundProbe.BLOCK_SAMPLES];
        for (int i = 0; i < voice.length; i++) {
            voice[i] = (short) (8_000 * Math.sin(2 * Math.PI * 1_000 * i / UltrasoundProbe.SAMPLE_RATE));
        }
        String[] values = UltrasoundProbe.format(
                UltrasoundProbe.bandPowers(blockWithSweep(5_000)), UltrasoundProbe.bandPowers(voice)).split(" ");

        assertEquals(1 + 2 * UltrasoundProbe.BANDS, values.length);
        assertTrue(Double.parseDouble(values[0]) > 50);
    }

    @Test
    public void gainBringsEveryLoudEnoughVolumeToTheTarget() {
        for (double volumeDb : new double[]{0, -9, UltrasoundProbe.TARGET_DB}) {
            assertEquals(UltrasoundProbe.TARGET_DB,
                    volumeDb + 20 * Math.log10(UltrasoundProbe.gain(volumeDb)), 1e-9);
        }
        assertEquals(1, UltrasoundProbe.gain(-40), 0);
    }

    @Test
    public void readsVolumeAsDecibelsOrLinearGain() {
        assertEquals(-31, UltrasoundProbe.toDb(0.028183829), 0.01);
        assertEquals(0, UltrasoundProbe.toDb(1), 0);
        assertEquals(-12, UltrasoundProbe.toDb(-12), 0);
        assertEquals(-96, UltrasoundProbe.toDb(Double.NEGATIVE_INFINITY), 0);
    }

    private static short[] blockWithSweep(int delay) {
        short[] block = new short[UltrasoundProbe.BLOCK_SAMPLES];
        short[] sweep = UltrasoundProbe.sweep();
        System.arraycopy(sweep, 0, block, delay, sweep.length);
        return block;
    }
}
