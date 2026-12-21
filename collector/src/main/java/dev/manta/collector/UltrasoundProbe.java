package dev.manta.collector;

import android.annotation.SuppressLint;
import android.media.AudioAttributes;
import android.media.AudioDeviceInfo;
import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioRecord;
import android.media.AudioRecordingConfiguration;
import android.media.AudioTrack;
import android.media.MediaRecorder;
import android.os.Handler;
import android.os.SystemClock;
import android.util.Log;

/** Plays a quiet 20-22 kHz sweep every two seconds and measures its echo, how the echo fades, and the sound just before it. */
final class UltrasoundProbe {
    interface Listener {
        void onStatus(String status);
        void onEcho(long timestampNs, String values);
        void onLevel(long timestampNs, AudioSpectrum.Bands bands);
    }

    static final int SAMPLE_RATE = 48_000;
    static final int BANDS = 10;
    private static final int START_HZ = 20_000;
    private static final int END_HZ = 22_000;
    private static final int SWEEP_SAMPLES = SAMPLE_RATE / 5;
    // A gradual start and end keep the sweep from producing an audible click.
    private static final int FADE_SAMPLES = SAMPLE_RATE / 50;
    // Just below full scale, which would overflow a 16-bit sample.
    private static final double AMPLITUDE = 0.99;
    // Sweep level after the notification volume. Louder volumes are turned down to it.
    static final double TARGET_DB = -31.5;
    private static final double SILENT_DB = -96;
    // Half a second holds the whole sweep even with about 300 ms of audio latency.
    static final int BLOCK_SAMPLES = SAMPLE_RATE / 2;
    static final int FRAME = 480;
    private static final int BIN_HZ = SAMPLE_RATE / FRAME;

    private final AudioManager audio;
    private final Handler callbackHandler;
    private final Listener listener;
    private volatile boolean stopped;

    UltrasoundProbe(AudioManager audio, Handler callbackHandler, Listener listener) {
        this.audio = audio;
        this.callbackHandler = callbackHandler;
        this.listener = listener;
    }

    void start() {
        new Thread(this::run, "MANTA ultrasound").start();
    }

    void stop() {
        stopped = true;
    }

    @SuppressLint("MissingPermission") // The service checks permission before starting the probe.
    private void run() {
        AudioTrack speaker = null;
        AudioRecord input = null;
        try {
            speaker = openSpeaker();
            boolean unprocessed = "true".equals(
                    audio.getProperty(AudioManager.PROPERTY_SUPPORT_AUDIO_SOURCE_UNPROCESSED));
            input = new AudioRecord.Builder()
                    .setAudioSource(unprocessed ? MediaRecorder.AudioSource.UNPROCESSED : MediaRecorder.AudioSource.MIC)
                    .setAudioFormat(format(AudioFormat.CHANNEL_IN_MONO))
                    .setBufferSizeInBytes(BLOCK_SAMPLES * Short.BYTES)
                    .build();
            input.startRecording();
            if (input.getRecordingState() != AudioRecord.RECORDSTATE_RECORDING) {
                report("unavailable");
                return;
            }
            report("registered");

            short[] block = new short[BLOCK_SAMPLES];
            AudioSpectrum spectrum = new AudioSpectrum(SAMPLE_RATE, BLOCK_SAMPLES);
            // Two blocks, so a sweep that arrives late still leaves room for its echoes.
            short[] response = new short[2 * BLOCK_SAMPLES];
            EchoProfile profile = new EchoProfile(sweep(), response.length);
            boolean wasSilenced = false;
            while (read(input, block)) {
                long levelTimestamp = SystemClock.elapsedRealtimeNanos();
                double[] background = bandPowers(block);
                AudioSpectrum.Bands level = spectrum.analyze(block);
                int volumeIndex = audio.getStreamVolume(AudioManager.STREAM_NOTIFICATION);
                double volumeDb = volumeDb(audio);
                speaker.stop();
                speaker.reloadStaticData();
                speaker.setVolume((float) gain(volumeDb));
                speaker.play();
                if (!read(input, block)) {
                    break;
                }
                long timestamp = SystemClock.elapsedRealtimeNanos();
                AudioRecordingConfiguration configuration = input.getActiveRecordingConfiguration();
                boolean silenced = configuration != null && configuration.isClientSilenced();
                if (silenced != wasSilenced) {
                    report(silenced ? "silenced" : "registered");
                    wasSilenced = silenced;
                }
                double[] sweepPowers = bandPowers(block);
                System.arraycopy(block, 0, response, 0, BLOCK_SAMPLES);
                if (!read(input, block)) {
                    break;
                }
                System.arraycopy(block, 0, response, BLOCK_SAMPLES, BLOCK_SAMPLES);
                if (!silenced) {
                    double volume = (double) volumeIndex
                            / audio.getStreamMaxVolume(AudioManager.STREAM_NOTIFICATION);
                    String values = format(sweepPowers, background) + " " + volume
                            + " " + Math.min(TARGET_DB, volumeDb) + EchoProfile.format(profile.measure(response));
                    post(() -> {
                        listener.onLevel(levelTimestamp, level);
                        listener.onEcho(timestamp, values);
                    });
                }
                // Let the sweep die out before the next background measurement.
                if (!read(input, block)) {
                    break;
                }
            }
        } catch (SecurityException denied) {
            report("permission_denied");
        } catch (RuntimeException failure) {
            Log.w("MANTA", "Ultrasound probe failed", failure);
            report("unavailable");
        } finally {
            if (input != null) {
                input.release();
            }
            if (speaker != null) {
                speaker.release();
            }
        }
    }

    /** Whether the notification volume is high enough for the sweep to reach its target level. */
    static boolean canReachTarget(AudioManager audio) {
        return volumeDb(audio) >= TARGET_DB;
    }

    private static double volumeDb(AudioManager audio) {
        int index = audio.getStreamVolume(AudioManager.STREAM_NOTIFICATION);
        return index == 0 ? SILENT_DB : toDb(audio.getStreamVolumeDb(
                AudioManager.STREAM_NOTIFICATION, index, AudioDeviceInfo.TYPE_BUILTIN_SPEAKER));
    }

    /** Samsung's getStreamVolumeDb returns a linear gain up to 1, while real decibels are never above 0. */
    static double toDb(double reported) {
        return Math.max(SILENT_DB, reported > 0 ? 20 * Math.log10(reported) : reported);
    }

    /** Linear track gain that brings the sweep down to the target. A track cannot be louder than 1. */
    static double gain(double volumeDb) {
        return Math.min(1, Math.pow(10, (TARGET_DB - volumeDb) / 20));
    }

    private AudioTrack openSpeaker() {
        short[] sweep = sweep();
        AudioTrack track = new AudioTrack.Builder()
                .setAudioAttributes(new AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build())
                .setAudioFormat(format(AudioFormat.CHANNEL_OUT_MONO))
                .setTransferMode(AudioTrack.MODE_STATIC)
                .setBufferSizeInBytes(sweep.length * Short.BYTES)
                .build();
        for (AudioDeviceInfo device : audio.getDevices(AudioManager.GET_DEVICES_OUTPUTS)) {
            if (device.getType() == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER) {
                track.setPreferredDevice(device);
            }
        }
        track.write(sweep, 0, sweep.length);
        return track;
    }

    private static AudioFormat format(int channelMask) {
        return new AudioFormat.Builder()
                .setSampleRate(SAMPLE_RATE)
                .setChannelMask(channelMask)
                .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                .build();
    }

    private boolean read(AudioRecord input, short[] block) {
        int offset = 0;
        while (!stopped && offset < block.length) {
            // Short reads keep stop() responsive.
            int count = input.read(block, offset, Math.min(FRAME * 4, block.length - offset));
            if (count < 0) {
                Log.w("MANTA", "AudioRecord read failed: " + count);
                report("unavailable");
                return false;
            }
            offset += count;
        }
        return !stopped;
    }

    private void report(String status) {
        post(() -> listener.onStatus(status));
    }

    private void post(Runnable callback) {
        callbackHandler.post(() -> {
            if (!stopped) {
                callback.run();
            }
        });
    }

    static short[] sweep() {
        short[] samples = new short[SWEEP_SAMPLES];
        for (int i = 0; i < samples.length; i++) {
            double time = (double) i / SAMPLE_RATE;
            double sweepRate = (double) (END_HZ - START_HZ) * SAMPLE_RATE / SWEEP_SAMPLES;
            double phase = 2 * Math.PI * (START_HZ * time + sweepRate * time * time / 2);
            double edge = Math.min(1, (double) Math.min(i, samples.length - 1 - i) / FADE_SAMPLES);
            double fade = 0.5 - 0.5 * Math.cos(Math.PI * edge);
            samples[i] = (short) Math.round(AMPLITUDE * AudioSpectrum.FULL_SCALE * fade * Math.sin(phase));
        }
        return samples;
    }

    /** Average power relative to digital full scale in ten 200 Hz bands from 20 to 22 kHz. */
    static double[] bandPowers(short[] samples) {
        double[] bands = new double[BANDS];
        int bins = (END_HZ - START_HZ) / BIN_HZ;
        int frames = samples.length / FRAME;
        for (int frame = 0; frame < frames; frame++) {
            for (int bin = 0; bin < bins; bin++) {
                bands[bin * BANDS / bins] += tonePower(samples, frame * FRAME, START_HZ + bin * BIN_HZ) / frames;
            }
        }
        return bands;
    }

    /** Goertzel power of one Hann-windowed frame at a single frequency. */
    static double tonePower(short[] samples, int start, int frequency) {
        double coefficient = 2 * Math.cos(2 * Math.PI * frequency / SAMPLE_RATE);
        double previous = 0;
        double beforePrevious = 0;
        double windowPower = 0;
        for (int i = 0; i < FRAME; i++) {
            double window = 0.5 - 0.5 * Math.cos(2 * Math.PI * i / FRAME);
            windowPower += window * window;
            double current = samples[start + i] / AudioSpectrum.FULL_SCALE * window
                    + coefficient * previous - beforePrevious;
            beforePrevious = previous;
            previous = current;
        }
        double magnitudeSquared = previous * previous + beforePrevious * beforePrevious
                - coefficient * previous * beforePrevious;
        return 2 * magnitudeSquared / (windowPower * FRAME);
    }

    /** Rise over background in dB, then ten sweep levels and ten background levels in dBFS. */
    static String format(double[] sweep, double[] background) {
        double sweepTotal = 0;
        double backgroundTotal = 0;
        StringBuilder levels = new StringBuilder();
        for (double power : sweep) {
            sweepTotal += power;
            levels.append(' ').append(decibels(power));
        }
        for (double power : background) {
            backgroundTotal += power;
            levels.append(' ').append(decibels(power));
        }
        return (decibels(sweepTotal) - decibels(backgroundTotal)) + levels.toString();
    }

    // Narrow bands can fall below the -96 dBFS floor used for the audible bands.
    private static double decibels(double power) {
        return 10 * Math.log10(Math.max(power, 1e-16));
    }
}
