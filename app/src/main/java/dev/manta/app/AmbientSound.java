package dev.manta.app;

import android.Manifest;
import android.annotation.SuppressLint;
import android.content.Context;
import android.content.pm.PackageManager;
import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioRecord;
import android.media.AudioRecordingConfiguration;
import android.media.MediaRecorder;
import android.util.Log;

import java.util.ArrayList;
import java.util.List;

/** Measures how loud the surroundings are while sensing. Keeps only the level, never the recording. */
final class AmbientSound {
    // Hears up to 8 kHz, the range of the collector's levels that the thresholds in AlertPolicy come from.
    private static final int SAMPLE_RATE = 16_000;

    private final int source;
    private volatile boolean stopped;
    private volatile double dbfs = Double.NaN;

    private AmbientSound(int source) {
        this.source = source;
    }

    /** Null without the microphone permission. */
    static AmbientSound start(Context context) {
        if (context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            return null;
        }
        // Like the collector, avoids processing that would even out loud and quiet places.
        boolean unprocessed = "true".equals(context.getSystemService(AudioManager.class)
                .getProperty(AudioManager.PROPERTY_SUPPORT_AUDIO_SOURCE_UNPROCESSED));
        AmbientSound sound = new AmbientSound(unprocessed
                ? MediaRecorder.AudioSource.UNPROCESSED : MediaRecorder.AudioSource.MIC);
        new Thread(sound::capture, "MANTA ambient sound").start();
        return sound;
    }

    /** Median level since the start, so that putting the phone down counts little. NaN before the first second or if Android silenced the microphone. */
    double dbfs() {
        return dbfs;
    }

    void stop() {
        stopped = true;
    }

    @SuppressLint("MissingPermission") // start() checks it.
    private void capture() {
        AudioRecord input = null;
        try {
            input = new AudioRecord.Builder()
                    .setAudioSource(source)
                    .setAudioFormat(new AudioFormat.Builder()
                            .setSampleRate(SAMPLE_RATE)
                            .setChannelMask(AudioFormat.CHANNEL_IN_MONO)
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .build())
                    .setBufferSizeInBytes(SAMPLE_RATE * Short.BYTES)
                    .build();
            input.startRecording();
            short[] block = new short[SAMPLE_RATE / 10];
            List<Double> levels = new ArrayList<>();
            while (!stopped) {
                for (int read = 0; read < block.length; ) {
                    int count = input.read(block, read, block.length - read);
                    if (count <= 0) {
                        throw new IllegalStateException("AudioRecord read failed: " + count);
                    }
                    read += count;
                }
                AudioRecordingConfiguration configuration = input.getActiveRecordingConfiguration();
                if (configuration != null && configuration.isClientSilenced()) {
                    Log.w("MANTA", "Android silenced the microphone");
                    dbfs = Double.NaN;
                    return;
                }
                levels.add(meanSquare(block));
                if (levels.size() >= 10) {
                    dbfs = dbfs(median(levels));
                }
            }
        } catch (RuntimeException failure) {
            Log.w("MANTA", "Ambient sound unavailable", failure);
            dbfs = Double.NaN;
        } finally {
            if (input != null) {
                input.release();
            }
        }
    }

    static double median(List<Double> values) {
        return values.stream().sorted().skip(values.size() / 2).findFirst().orElse(Double.NaN);
    }

    /** Leaves out any constant offset of the microphone. */
    static double meanSquare(short[] samples) {
        double sum = 0;
        double squares = 0;
        for (short sample : samples) {
            sum += sample;
            squares += (double) sample * sample;
        }
        double mean = sum / samples.length;
        return squares / samples.length - mean * mean;
    }

    /** NaN for digital silence, which a working microphone does not give. */
    static double dbfs(double meanSquare) {
        return meanSquare == 0 ? Double.NaN : 10 * Math.log10(meanSquare / (32_768.0 * 32_768.0));
    }
}
