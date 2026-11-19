package dev.manta.collector;

import org.junit.Test;

import static org.junit.Assert.assertEquals;

public final class MicrophoneSamplerTest {
    @Test
    public void calculatesRmsFromAllSamplesInTheWindow() {
        short[] samples = {16384, -16384, 0, 0};

        assertEquals(-9.0309, MicrophoneSampler.rmsDbfs(samples), 0.0001);
    }

    @Test
    public void silenceHasAFiniteFloorAndFullScaleIsZero() {
        assertEquals(-96.0, MicrophoneSampler.rmsDbfs(new short[16_000]), 0.0);
        assertEquals(0.0, MicrophoneSampler.rmsDbfs(new short[]{Short.MIN_VALUE}), 0.0);
    }
}
