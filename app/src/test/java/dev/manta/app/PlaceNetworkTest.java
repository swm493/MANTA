package dev.manta.app;

import org.junit.Test;

import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;

import dev.manta.app.AlertPolicy.Situation;
import dev.manta.app.PlaceNetwork.Chances;

import static org.junit.Assert.assertEquals;

public final class PlaceNetworkTest {
    /** The samples are recorded windows with PyTorch's answers, written by manta_export.py with the weights. */
    @Test
    public void givesTheSameAnswersAsPyTorch() throws IOException {
        try (InputStream weights = new BufferedInputStream(new FileInputStream("src/main/res/raw/place_network.bin"));
             DataInputStream samples = new DataInputStream(new BufferedInputStream(
                     PlaceNetworkTest.class.getResourceAsStream("/place_network_samples.bin")))) {
            PlaceNetwork network = new PlaceNetwork(weights);
            assertEquals("Nothing may follow the last layer", -1, weights.read());
            for (int count = samples.readInt(); count > 0; count--) {
                float[][] motion = new float[PlaceNetwork.AXES][network.seconds * PlaceNetwork.RATE_HZ];
                for (float[] axis : motion) {
                    for (int t = 0; t < axis.length; t++) {
                        axis[t] = samples.readFloat();
                    }
                }
                Chances chances = network.judge(motion, samples.readFloat(), samples.readFloat());
                double skin = samples.readFloat();
                double inside = samples.readFloat();
                assertEquals(skin, chances.held(), 1e-3);
                assertEquals((1 - skin) * inside, chances.inside(), 1e-3);
                assertEquals(1, chances.held() + chances.outside() + chances.inside(), 1e-9);
            }
        }
    }

    @Test
    public void onlyASureAnswerCounts() {
        assertEquals(Situation.HELD, new Chances(.8, .1, .1).situation());
        assertEquals(Situation.OUTSIDE, new Chances(.05, .9, .05).situation());
        assertEquals(Situation.INSIDE, new Chances(.05, .05, .9).situation());
        assertEquals(Situation.UNCERTAIN, new Chances(.7, .2, .1).situation());
    }
}
