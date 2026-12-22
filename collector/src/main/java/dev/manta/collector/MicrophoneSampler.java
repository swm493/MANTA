package dev.manta.collector;

import android.annotation.SuppressLint;
import android.media.AudioFormat;
import android.media.AudioRecord;
import android.media.AudioRecordingConfiguration;
import android.media.MediaRecorder;
import android.os.Handler;
import android.os.SystemClock;
import android.util.Log;

import static dev.manta.collector.AudioSpectrum.SAMPLE_RATE;

final class MicrophoneSampler {
    interface Listener {
        void onStatus(String status);
        void onLevel(long timestampNs, double dbfs, AudioSpectrum.Bands bands);
    }

    private final int windowSamples;
    private final Handler callbackHandler;
    private final Listener listener;
    private final Thread worker = new Thread(this::capture, "MANTA microphone");
    private volatile boolean stopped;

    MicrophoneSampler(int windowSamples, Handler callbackHandler, Listener listener) {
        this.windowSamples = windowSamples;
        this.callbackHandler = callbackHandler;
        this.listener = listener;
    }

    void start() {
        worker.start();
    }

    void stop() {
        stopped = true;
        worker.interrupt();
    }

    @SuppressLint("MissingPermission") // The service checks permission before starting capture.
    private void capture() {
        AudioRecord input = null;
        try {
            if (stopped) {
                return;
            }
            int minimumBytes = AudioRecord.getMinBufferSize(SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT);
            if (minimumBytes <= 0) {
                report("unavailable");
                return;
            }
            input = new AudioRecord.Builder()
                    .setAudioSource(MediaRecorder.AudioSource.MIC)
                    .setAudioFormat(new AudioFormat.Builder()
                            .setSampleRate(SAMPLE_RATE)
                            .setChannelMask(AudioFormat.CHANNEL_IN_MONO)
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .build())
                    .setBufferSizeInBytes(Math.max(minimumBytes, SAMPLE_RATE * Short.BYTES))
                    .build();
            if (stopped) {
                return;
            }
            input.startRecording();
            if (input.getRecordingState() != AudioRecord.RECORDSTATE_RECORDING) {
                report("unavailable");
                return;
            }
            report("registered");

            short[] samples = new short[windowSamples];
            AudioSpectrum spectrum = new AudioSpectrum(SAMPLE_RATE, windowSamples);
            int offset = 0;
            boolean wasSilenced = false;
            while (!stopped) {
                int count = input.read(samples, offset, samples.length - offset, AudioRecord.READ_NON_BLOCKING);
                if (count < 0) {
                    Log.w("MANTA", "AudioRecord read failed: " + count);
                    report("unavailable");
                    break;
                }
                if (count == 0) {
                    Thread.sleep(20);
                    continue;
                }
                offset += count;
                if (offset == samples.length) {
                    AudioRecordingConfiguration configuration = input.getActiveRecordingConfiguration();
                    boolean silenced = configuration != null && configuration.isClientSilenced();
                    if (silenced != wasSilenced) {
                        report(silenced ? "silenced" : "registered");
                        wasSilenced = silenced;
                    }
                    if (!silenced) {
                        long timestamp = SystemClock.elapsedRealtimeNanos();
                        double dbfs = rmsDbfs(samples);
                        AudioSpectrum.Bands bands = spectrum.analyze(samples);
                        post(() -> listener.onLevel(timestamp, dbfs, bands));
                    }
                    offset = 0;
                }
            }
        } catch (InterruptedException stoppedByService) {
            Thread.currentThread().interrupt();
        } catch (SecurityException denied) {
            report("permission_denied");
        } catch (RuntimeException failure) {
            Log.w("MANTA", "Microphone capture failed", failure);
            report("unavailable");
        } finally {
            if (input != null) {
                input.release();
            }
        }
    }

    private void report(String status) {
        post(() -> listener.onStatus(status));
    }

    private void post(Runnable callback) {
        if (!stopped) {
            callbackHandler.post(() -> {
                if (!stopped) {
                    callback.run();
                }
            });
        }
    }

    static double rmsDbfs(short[] samples) {
        long squares = 0;
        for (short sample : samples) {
            squares += sample * sample;
        }
        double fullScale = AudioSpectrum.FULL_SCALE;
        return AudioSpectrum.dbfs(squares / (samples.length * fullScale * fullScale));
    }
}
