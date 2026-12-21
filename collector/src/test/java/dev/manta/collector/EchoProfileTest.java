package dev.manta.collector;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.util.Arrays;
import org.junit.Test;

public class EchoProfileTest {
    private static final int RATE = UltrasoundProbe.SAMPLE_RATE;

    /** A block holding the sweep at the given delay and a copy 20 dB weaker 2 ms later. */
    private static short[] blockWithEcho(int delay) {
        short[] sweep = UltrasoundProbe.sweep();
        short[] block = new short[UltrasoundProbe.BLOCK_SAMPLES];
        int echo = 2 * RATE / 1000;
        for (int i = 0; i < sweep.length; i++) {
            if (delay + i < block.length) {
                block[delay + i] += (short) (sweep[i] * 0.5);
            }
            if (delay + echo + i < block.length) {
                block[delay + echo + i] += (short) (sweep[i] * 0.05);
            }
        }
        return block;
    }

    private static double level(double[] profile, double milliseconds) {
        return profile[1 + EchoProfile.BEFORE + (int) (milliseconds * 4)];
    }

    @Test
    public void findsTheArrivalAndAnEchoTwoMillisecondsLater() {
        EchoProfile profile = new EchoProfile(UltrasoundProbe.sweep(), UltrasoundProbe.BLOCK_SAMPLES);
        double[] result = profile.measure(blockWithEcho(RATE / 10));

        assertEquals(EchoProfile.VALUES, result.length);
        assertEquals(100, result[0], 0.05);
        assertEquals(0, level(result, 0), 1);
        // The echo has a tenth of the amplitude, so its pulse is about 20 dB below the arrival.
        assertEquals(-20, level(result, 2), 3);
        assertTrue(level(result, 10) < -40);
        assertTrue(level(result, 2) > level(result, 1) + 10);
    }

    @Test
    public void measuresASweepThatArrivesLateInTheFirstBlock() {
        EchoProfile profile = new EchoProfile(UltrasoundProbe.sweep(), 2 * UltrasoundProbe.BLOCK_SAMPLES);
        short[] response = Arrays.copyOf(blockWithEcho(29 * RATE / 100), 2 * UltrasoundProbe.BLOCK_SAMPLES);
        double[] result = profile.measure(response);

        assertEquals(290, result[0], 0.05);
        assertEquals(-20, level(result, 2), 3);
    }

    @Test
    public void leavesLevelsOutWhenTheArrivalIsAtTheBlockStart() {
        EchoProfile profile = new EchoProfile(UltrasoundProbe.sweep(), UltrasoundProbe.BLOCK_SAMPLES);
        double[] result = profile.measure(blockWithEcho(RATE / 2000));

        for (int i = 1; i < result.length; i++) {
            assertTrue(Double.isNaN(result[i]));
        }
        assertTrue(EchoProfile.format(result).endsWith(" NaN"));
    }
}
