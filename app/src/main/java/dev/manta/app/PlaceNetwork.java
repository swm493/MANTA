package dev.manta.app;

import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;

import dev.manta.app.AlertPolicy.Situation;

/**
 * The CNN that judges where the phone is, trained and written to res/raw/place_network.bin by manta_export.py in
 * MANTA_Analysis. Both must change together.
 */
final class PlaceNetwork {
    static final int RATE_HZ = 50;
    static final int AXES = 6;
    // Brings readings from a still desk to a hard shake into a similar range. Acceleration first, then rotation.
    private static final double[] SCALE = {0.02, 0.02, 0.02, 0.002, 0.002, 0.002, 0.02, 0.002};
    private static final int POOL = 3;

    /** Weights are [output][input][kernel]. A dense layer has a kernel of 1. */
    private record Layer(float[][][] weights, float[] bias) {}

    /** How sure the network is of each place, from 0 to 1. They add up to 1. */
    record Chances(double held, double outside, double inside) {
        // Chosen on recordings the network had not seen. Below it, sensing goes on.
        static final double SURE = 0.8;

        Situation situation() {
            if (held >= SURE) {
                return Situation.HELD;
            }
            if (outside >= SURE) {
                return Situation.OUTSIDE;
            }
            return inside >= SURE ? Situation.INSIDE : Situation.UNCERTAIN;
        }
    }

    final int seconds;
    private final Layer[] convolutions = new Layer[3];
    private final Layer hidden;
    private final Layer output;

    PlaceNetwork(InputStream source) throws IOException {
        DataInputStream data = new DataInputStream(source);
        seconds = data.readInt();
        for (int i = 0; i < convolutions.length; i++) {
            convolutions[i] = readLayer(data);
        }
        hidden = readLayer(data);
        output = readLayer(data);
    }

    private static Layer readLayer(DataInputStream data) throws IOException {
        float[][][] weights = new float[data.readInt()][data.readInt()][data.readInt()];
        for (float[][] inputs : weights) {
            for (float[] kernel : inputs) {
                readFloats(data, kernel);
            }
        }
        float[] bias = new float[weights.length];
        readFloats(data, bias);
        return new Layer(weights, bias);
    }

    private static void readFloats(DataInputStream data, float[] values) throws IOException {
        for (int i = 0; i < values.length; i++) {
            values[i] = data.readFloat();
        }
    }

    /**
     * Takes acceleration x, y, z and rotation x, y, z at RATE_HZ. A NaN lux means there is no light reading.
     * Facing is 1 when the screen faces straight up and -1 when it faces straight down.
     */
    Chances judge(float[][] motion, double lux, double facing) {
        int length = motion[0].length;
        float[][] signal = new float[SCALE.length][length];
        for (int t = 0; t < length; t++) {
            for (int axis = 0; axis < AXES; axis++) {
                signal[axis][t] = compress(motion[axis][t], axis);
            }
            signal[AXES][t] = compress(size(motion, 0, t), AXES);
            signal[AXES + 1][t] = compress(size(motion, 3, t), AXES + 1);
        }
        for (Layer layer : convolutions) {
            signal = pool(rectify(convolve(layer, signal)));
        }
        int width = signal.length;
        float[][] summary = new float[2 * width + 3][1];
        for (int channel = 0; channel < width; channel++) {
            float sum = 0;
            float largest = Float.NEGATIVE_INFINITY;
            for (float value : signal[channel]) {
                sum += value;
                largest = Math.max(largest, value);
            }
            summary[channel][0] = sum / signal[channel].length;
            summary[width + channel][0] = largest;
        }
        summary[2 * width][0] = Double.isNaN(lux) ? 0 : (float) (Math.log1p(lux) / 5);
        summary[2 * width + 1][0] = Double.isNaN(lux) ? 1 : 0;
        summary[2 * width + 2][0] = (float) facing;
        float[][] answer = convolve(output, rectify(convolve(hidden, summary)));
        double skin = sigmoid(answer[0][0]);
        double inside = sigmoid(answer[1][0]);
        return new Chances(skin, (1 - skin) * (1 - inside), (1 - skin) * inside);
    }

    private static double size(float[][] motion, int first, int t) {
        double x = motion[first][t];
        double y = motion[first + 1][t];
        double z = motion[first + 2][t];
        return Math.sqrt(x * x + y * y + z * z);
    }

    private static float compress(double value, int channel) {
        double scaled = Math.abs(value) / SCALE[channel];
        // asinh, which java.lang.Math lacks.
        return (float) (Math.copySign(Math.log(scaled + Math.sqrt(scaled * scaled + 1)), value) / 3);
    }

    private static float[][] convolve(Layer layer, float[][] signal) {
        int length = signal[0].length;
        float[][] result = new float[layer.bias.length][length];
        for (int out = 0; out < result.length; out++) {
            for (int t = 0; t < length; t++) {
                float sum = layer.bias[out];
                for (int in = 0; in < signal.length; in++) {
                    float[] kernel = layer.weights[out][in];
                    int start = t - kernel.length / 2;
                    for (int k = Math.max(0, -start); k < kernel.length && start + k < length; k++) {
                        sum += kernel[k] * signal[in][start + k];
                    }
                }
                result[out][t] = sum;
            }
        }
        return result;
    }

    private static float[][] rectify(float[][] signal) {
        for (float[] channel : signal) {
            for (int t = 0; t < channel.length; t++) {
                channel[t] = Math.max(0, channel[t]);
            }
        }
        return signal;
    }

    private static float[][] pool(float[][] signal) {
        float[][] result = new float[signal.length][signal[0].length / POOL];
        for (int channel = 0; channel < result.length; channel++) {
            for (int t = 0; t < result[channel].length; t++) {
                float largest = signal[channel][t * POOL];
                for (int k = 1; k < POOL; k++) {
                    largest = Math.max(largest, signal[channel][t * POOL + k]);
                }
                result[channel][t] = largest;
            }
        }
        return result;
    }

    private static double sigmoid(double value) {
        return 1 / (1 + Math.exp(-value));
    }
}
