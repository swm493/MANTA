package dev.manta.collector;

import android.Manifest;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.ContentValues;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ServiceInfo;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.hardware.TriggerEvent;
import android.hardware.TriggerEventListener;
import android.media.AudioAttributes;
import android.media.AudioManager;
import android.media.Ringtone;
import android.media.RingtoneManager;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;
import android.os.SystemClock;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.provider.MediaStore;
import android.provider.Settings;
import android.util.Log;

import java.io.BufferedWriter;
import java.io.IOException;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;

public final class RecordingService extends Service implements SensorEventListener {
    static final String MEASUREMENT_NAME = "measurement_name";
    static final String ULTRASOUND = "ultrasound";
    static final String VIBRATION = "vibration";
    static final String ALERTS = "alerts";
    private static final String STOP = "dev.manta.collector.STOP";
    private static final String CHANNEL = "recording";
    private static final long SESSION_MS = 5 * 60 * 1000;
    private static final int SAMPLE_PERIOD_US = 20_000;
    private static final long VIBRATION_SESSION_MS = 40_000;
    private static final long VIBRATION_EVERY_MS = 2_500;
    // Leaves time to react and put the phone back, and varies so that nobody can expect the next one.
    private static final long ALERT_EVERY_MS = 15_000;
    private static final long ALERT_VARIES_MS = 5_000;
    // The same as SituationAlert in the app.
    private static final long SOUND_WAIT_MS = 5_000;
    // The same as SituationAlert.vibrate in the app at full strength.
    private static final long[] VIBRATION_MS = {500, 150, 500};
    private static final int[] VIBRATION_AMPLITUDE = {255, 0, 255};
    private static final String MICROPHONE_COLUMNS =
            "0,,manta.audio.rms_dbfs,Microphone RMS (dBFS)";
    private static final String MICROPHONE_BAND_COLUMNS =
            "-1,,manta.audio.band_energy,Microphone Band Energy";
    private static final String ULTRASOUND_COLUMNS =
            "-2,,manta.ultrasound.echo,Ultrasound Echo";
    private static final DateTimeFormatter FILE_TIME =
            DateTimeFormatter.ofPattern("uuuuMMdd_HHmmss_SSS", Locale.ROOT).withZone(ZoneOffset.UTC);

    static boolean recording;
    static String status;
    static final HashSet<Runnable> statusListeners = new HashSet<>();
    private final Handler handler = new Handler(Looper.getMainLooper());
    private SensorManager sensors;
    private PowerManager power;
    private PowerManager.WakeLock wakeLock;
    private MicrophoneSampler microphone;
    private boolean useUltrasound;
    private UltrasoundProbe ultrasound;
    private boolean useVibration;
    private boolean useAlerts;
    private MotionChange motion;
    private boolean litBefore;
    private Ringtone ringtone;
    private int reactions;
    private int sounds;
    private int microphoneStatus = R.string.mic_unavailable;
    private double ultrasoundRise = Double.NaN;
    private BufferedWriter csv;
    private String filename;
    private String measurementName;
    private long startedNs;
    private long startedEpochMs;
    private int nextSensorId = 1;
    private boolean watchingDynamicSensors;
    private final HashMap<Sensor, String> sensorColumns = new HashMap<>();
    private final HashSet<Sensor> activeSensors = new HashSet<>();
    private final SampleWindow samples = new SampleWindow();

    private final TriggerEventListener triggers = new TriggerEventListener() {
        @Override
        public void onTrigger(TriggerEvent event) {
            if (recordSample(event.sensor, event.timestamp, "", event.values)) {
                try {
                    if (!sensors.requestTriggerSensor(this, event.sensor)) {
                        loseTrigger(event.sensor, "trigger_rearm_failed");
                    }
                } catch (SecurityException denied) {
                    loseTrigger(event.sensor, "permission_denied");
                } catch (RuntimeException failure) {
                    Log.w("MANTA", "Trigger registration failed", failure);
                    loseTrigger(event.sensor, "trigger_rearm_failed");
                }
            }
        }
    };

    private final SensorManager.DynamicSensorCallback dynamicSensors =
            new SensorManager.DynamicSensorCallback() {
                @Override
                public void onDynamicSensorConnected(Sensor sensor) {
                    if (!recording) {
                        return;
                    }
                    try {
                        registerSensor(sensor);
                        publishRecording();
                    } catch (IOException failure) {
                        fail(R.string.write_error, failure);
                    }
                }

                @Override
                public void onDynamicSensorDisconnected(Sensor sensor) {
                    if (!recording) {
                        return;
                    }
                    activeSensors.remove(sensor);
                    String columns = sensorColumns.remove(sensor);
                    if (columns != null) {
                        recordStatus("disconnected", columns);
                        if (recording) {
                            publishRecording();
                        }
                    }
                }
            };

    private final Runnable heartbeat = new Runnable() {
        @Override
        public void run() {
            try {
                writeRow(SystemClock.elapsedRealtimeNanos(), "state", ",,,", "", "");
                samples.writeMature(SystemClock.elapsedRealtimeNanos() - startedNs, csv);
                csv.flush();
                handler.postDelayed(this, 1000);
            } catch (IOException failure) {
                fail(R.string.write_error, failure);
            }
        }
    };

    /** Rings as the app does when nobody reacted to the vibration. */
    private final Runnable ring = () -> {
        if (power.isInteractive() && !litBefore) {
            alertEnds("reaction_screen");
            return;
        }
        ringtone = RingtoneManager.getRingtone(this, Settings.System.DEFAULT_NOTIFICATION_URI);
        if (ringtone != null) {
            // The app mutes notification sounds while it has notification access.
            ringtone.setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build());
            ringtone.play();
        }
        alertEnds("sound");
    };

    private final Runnable vibration = new Runnable() {
        @Override
        public void run() {
            recordStatus("vibrate", ",,,");
            // The alarm usage also vibrates in silent mode.
            getSystemService(Vibrator.class).vibrate(
                    VibrationEffect.createWaveform(VIBRATION_MS, VIBRATION_AMPLITUDE, -1),
                    new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build());
            if (useAlerts) {
                motion.vibrationStarts(SystemClock.elapsedRealtimeNanos());
                litBefore = power.isInteractive();
                handler.postDelayed(ring, SOUND_WAIT_MS);
            }
            handler.postDelayed(this, useAlerts
                    ? ALERT_EVERY_MS + (long) (Math.random() * ALERT_VARIES_MS) : VIBRATION_EVERY_MS);
        }
    };

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent == null || STOP.equals(intent.getAction())) {
            stopSelf();
            return START_NOT_STICKY;
        }
        if (recording) {
            return START_NOT_STICKY;
        }

        try {
            startRecordingForeground();
            String name = intent.getStringExtra(MEASUREMENT_NAME);
            if (name == null || name.trim().isEmpty() || name.length() > 80) {
                fail(R.string.name_required, null);
                return START_NOT_STICKY;
            }
            measurementName = csvText(name);
            useUltrasound = intent.getBooleanExtra(ULTRASOUND, false);
            useVibration = intent.getBooleanExtra(VIBRATION, false);
            useAlerts = intent.getBooleanExtra(ALERTS, false);
            motion = new MotionChange();
            sensors = getSystemService(SensorManager.class);
            power = getSystemService(PowerManager.class);

            startedNs = SystemClock.elapsedRealtimeNanos();
            startedEpochMs = System.currentTimeMillis();
            String fileLabel = name.replaceAll("[^\\p{L}\\p{N}_-]+", "_");
            int fileLabelEnd = fileLabel.offsetByCodePoints(0,
                    Math.min(32, fileLabel.codePointCount(0, fileLabel.length())));
            // The label starts with the situation number, so files sort by situation.
            filename = fileLabel.substring(0, fileLabelEnd) + "_"
                    + FILE_TIME.format(Instant.ofEpochMilli(startedEpochMs)) + ".csv";
            openCsv();

            wakeLock = power.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "MANTA:SensorRecording");
            wakeLock.acquire(SESSION_MS + 10_000);
            recording = true;
            publish(getString(R.string.warmup));
            // On-change sensors report their initial value when registered.
            handler.postDelayed(this::startSensors, SampleWindow.TRIM_NS / 1_000_000);
            handler.postDelayed(this::stopSelf, useVibration ? VIBRATION_SESSION_MS : SESSION_MS);
        } catch (IOException | RuntimeException failure) {
            fail(R.string.start_error, failure);
        }
        return START_NOT_STICKY;
    }

    private void startSensors() {
        try {
            for (Sensor sensor : sensors.getSensorList(Sensor.TYPE_ALL)) {
                registerSensor(sensor);
            }
            for (Sensor sensor : sensors.getDynamicSensorList(Sensor.TYPE_ALL)) {
                registerSensor(sensor);
            }
            startMicrophone();
            if (activeSensors.isEmpty() && microphone == null && ultrasound == null) {
                fail(R.string.no_active_sensors, null);
                return;
            }
            if (sensors.isDynamicSensorDiscoverySupported()) {
                sensors.registerDynamicSensorCallback(dynamicSensors, handler);
                watchingDynamicSensors = true;
            }
            publishRecording();
            handler.post(heartbeat);
            if (useAlerts) {
                handler.postDelayed(vibration, ALERT_EVERY_MS);
            } else if (useVibration) {
                handler.postDelayed(vibration, 1000);
            }
        } catch (IOException | RuntimeException failure) {
            fail(R.string.start_error, failure);
        }
    }

    private void startRecordingForeground() {
        int sensorType = Build.VERSION.SDK_INT >= 34
                ? ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE : 0;
        Notification notification = notification();
        if (getPackageManager().hasSystemFeature(PackageManager.FEATURE_MICROPHONE)) {
            if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                try {
                    startForeground(1, notification, sensorType | ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE);
                    microphoneStatus = R.string.mic_waiting;
                    return;
                } catch (SecurityException unavailable) {
                    Log.w("MANTA", "Foreground microphone access unavailable", unavailable);
                }
            } else {
                microphoneStatus = R.string.mic_permission_denied;
            }
        }
        startForeground(1, notification, sensorType);
    }

    private void startMicrophone() {
        if (microphoneStatus != R.string.mic_waiting) {
            String event = microphoneStatus == R.string.mic_permission_denied
                    ? "permission_denied" : "unavailable";
            recordMicrophoneStatus(event);
            return;
        }
        if (useUltrasound) {
            // The probe also measures sound: a 16 kHz client could make Android open the input without ultrasound.
            ultrasound = new UltrasoundProbe(getSystemService(AudioManager.class), handler,
                    new UltrasoundProbe.Listener() {
                        @Override
                        public void onStatus(String event) {
                            updateMicrophoneStatus(event);
                        }

                        @Override
                        public void onEcho(long timestampNs, String values) {
                            if (!recording) {
                                return;
                            }
                            try {
                                writeRow(timestampNs, "sample", ULTRASOUND_COLUMNS, "", values);
                                ultrasoundRise = Double.parseDouble(values.substring(0, values.indexOf(' ')));
                                publishRecording();
                            } catch (IOException failure) {
                                fail(R.string.write_error, failure);
                            }
                        }

                        @Override
                        public void onLevel(long timestampNs, AudioSpectrum.Bands bands) {
                            recordLevel(timestampNs, bands.totalDbfs(), bands);
                        }
                    });
            ultrasound.start();
            return;
        }
        // Short windows tell the sound of the vibration from the pauses around it.
        int windowSamples = useVibration ? AudioSpectrum.SAMPLE_RATE / 10 : AudioSpectrum.SAMPLE_RATE;
        microphone = new MicrophoneSampler(windowSamples, handler, new MicrophoneSampler.Listener() {
            @Override
            public void onStatus(String event) {
                updateMicrophoneStatus(event);
            }

            @Override
            public void onLevel(long timestampNs, double dbfs, AudioSpectrum.Bands bands) {
                recordLevel(timestampNs, dbfs, bands);
            }
        });
        microphone.start();
    }

    private void recordLevel(long timestampNs, double dbfs, AudioSpectrum.Bands bands) {
        if (!recording) {
            return;
        }
        try {
            writeRow(timestampNs, "sample", MICROPHONE_COLUMNS, "", Double.toString(dbfs));
            String values = bands.lowDbfs() + " " + bands.midDbfs() + " " + bands.highDbfs();
            writeRow(timestampNs, "sample", MICROPHONE_BAND_COLUMNS, "", values);
        } catch (IOException failure) {
            fail(R.string.write_error, failure);
        }
    }

    private void updateMicrophoneStatus(String event) {
        if (!recording) {
            return;
        }
        microphoneStatus = switch (event) {
            case "registered" -> R.string.mic_recording;
            case "permission_denied" -> R.string.mic_permission_denied;
            case "silenced" -> R.string.mic_silenced;
            default -> R.string.mic_unavailable;
        };
        ultrasoundRise = Double.NaN;
        recordMicrophoneStatus(event);
        if (recording) {
            publishRecording();
        }
    }

    private void recordMicrophoneStatus(String event) {
        if (useUltrasound) {
            recordStatus(event, ULTRASOUND_COLUMNS);
        }
        if (recording) {
            recordStatus(event, MICROPHONE_COLUMNS);
        }
        if (recording) {
            recordStatus(event, MICROPHONE_BAND_COLUMNS);
        }
    }

    private Notification notification() {
        NotificationManager manager = getSystemService(NotificationManager.class);
        manager.createNotificationChannel(
                new NotificationChannel(CHANNEL, getString(R.string.channel), NotificationManager.IMPORTANCE_LOW));
        int pendingFlags = PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT;
        PendingIntent open = PendingIntent.getActivity(this, 0,
                new Intent(this, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP), pendingFlags);
        PendingIntent stop = PendingIntent.getService(this, 1,
                new Intent(this, RecordingService.class).setAction(STOP), pendingFlags);
        return new Notification.Builder(this, CHANNEL)
                .setSmallIcon(android.R.drawable.ic_menu_compass)
                .setContentTitle(getString(R.string.app_name))
                .setContentText(getString(R.string.channel))
                .setContentIntent(open)
                .setOngoing(true)
                .addAction(new Notification.Action.Builder(null, getString(R.string.stop), stop).build())
                .build();
    }

    private void registerSensor(Sensor sensor) throws IOException {
        if (sensorColumns.containsKey(sensor)) {
            return;
        }
        String columns = nextSensorId++ + "," + sensor.getType() + ","
                + csvText(sensor.getStringType()) + "," + csvText(sensor.getName());
        sensorColumns.put(sensor, columns);
        String result = "unavailable";
        // The motor shakes the phone at about 150 Hz, far above what 50 Hz samples can show.
        int period = useVibration && (sensor.getType() == Sensor.TYPE_ACCELEROMETER
                || sensor.getType() == Sensor.TYPE_GYROSCOPE) ? SensorManager.SENSOR_DELAY_FASTEST : SAMPLE_PERIOD_US;
        try {
            boolean registered = sensor.getReportingMode() == Sensor.REPORTING_MODE_ONE_SHOT
                    ? sensors.requestTriggerSensor(triggers, sensor)
                    : sensors.registerListener(this, sensor, period, handler);
            if (registered) {
                activeSensors.add(sensor);
                result = "registered";
            }
        } catch (SecurityException denied) {
            result = "permission_denied";
        } catch (RuntimeException failure) {
            Log.w("MANTA", "Sensor registration failed: " + sensor.getName(), failure);
        }
        writeRow(SystemClock.elapsedRealtimeNanos(), result, columns, "", "");
    }

    private void loseTrigger(Sensor sensor, String reason) {
        activeSensors.remove(sensor);
        recordStatus(reason, sensorColumns.get(sensor));
        if (recording) {
            publishRecording();
        }
    }

    /** Records what came of an alert and starts to follow the movement before the next one. */
    private void alertEnds(String outcome) {
        handler.removeCallbacks(ring);
        motion = new MotionChange();
        if (outcome.equals("sound")) {
            sounds++;
        } else {
            reactions++;
        }
        recordStatus(outcome, ",,,");
        publishRecording();
    }

    private void recordStatus(String kind, String columns) {
        try {
            writeRow(SystemClock.elapsedRealtimeNanos(), kind, columns, "", "");
        } catch (IOException failure) {
            fail(R.string.write_error, failure);
        }
    }

    private void openCsv() throws IOException {
        ContentValues values = new ContentValues();
        values.put(MediaStore.MediaColumns.DISPLAY_NAME, filename);
        values.put(MediaStore.MediaColumns.MIME_TYPE, "text/csv");
        values.put(MediaStore.MediaColumns.RELATIVE_PATH, "Download/MANTA/");
        Uri uri = getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values);
        if (uri == null) {
            throw new IOException("Unable to create the CSV file");
        }
        try {
            OutputStream stream = getContentResolver().openOutputStream(uri);
            if (stream == null) {
                throw new IOException("Unable to open the CSV file");
            }
            csv = new BufferedWriter(new OutputStreamWriter(stream, StandardCharsets.UTF_8));
            csv.write("epoch_ms,elapsed_ns,name,event,sensor_id,sensor_type,sensor_type_name,"
                    + "sensor_name,accuracy,interactive,values\n");
            csv.flush();
        } catch (IOException failure) {
            closeCsv();
            getContentResolver().delete(uri, null, null);
            throw failure;
        }
    }

    @Override
    public void onSensorChanged(SensorEvent event) {
        recordSample(event.sensor, event.timestamp, Integer.toString(event.accuracy), event.values);
        if (useAlerts && event.sensor.getType() == Sensor.TYPE_ACCELEROMETER) {
            String change = motion.add(event.timestamp, event.values);
            if (change != null) {
                alertEnds("reaction_" + change);
            }
        }
    }

    private boolean recordSample(Sensor sensor, long timestamp, String accuracy, float[] values) {
        if (!recording || !activeSensors.contains(sensor)) {
            return false;
        }
        StringBuilder raw = new StringBuilder();
        for (float value : values) {
            if (raw.length() > 0) {
                raw.append(' ');
            }
            raw.append(value);
        }
        try {
            writeRow(timestamp, "sample", sensorColumns.get(sensor), accuracy, raw.toString());
            return true;
        } catch (IOException failure) {
            fail(R.string.write_error, failure);
            return false;
        }
    }

    private void writeRow(long timestamp, String kind, String columns, String accuracy, String values)
            throws IOException {
        long elapsed = Math.max(0, timestamp - startedNs);
        String row = (startedEpochMs + elapsed / 1_000_000) + "," + elapsed + "," + measurementName
                + "," + kind + "," + columns + "," + accuracy + "," + power.isInteractive() + "," + values + "\n";
        if ("sample".equals(kind) || "state".equals(kind)) {
            samples.add(elapsed, row);
        } else {
            csv.write(row);
        }
    }

    private static String csvText(String text) {
        if (!text.isEmpty() && "=+-@\t\r\n".indexOf(text.charAt(0)) >= 0) {
            text = "'" + text;
        }
        return "\"" + text.replace("\"", "\"\"") + "\"";
    }

    @Override
    public void onAccuracyChanged(Sensor sensor, int accuracy) {
    }

    private void publish(String message) {
        status = message;
        statusListeners.forEach(Runnable::run);
    }

    private void publishRecording() {
        String input = getString(useUltrasound ? R.string.ultrasound_status : R.string.microphone_status,
                getString(microphoneStatus));
        if (!Double.isNaN(ultrasoundRise)) {
            input += getString(R.string.ultrasound_rise, ultrasoundRise);
        }
        if (useAlerts) {
            input += "\n" + getString(R.string.alert_counts, reactions, sounds);
        }
        publish(getString(R.string.recording, activeSensors.size(), sensorColumns.size(), input, filename));
    }

    private void fail(int message, Exception failure) {
        if (failure != null) {
            Log.e("MANTA", getString(message), failure);
        }
        recording = false;
        publish(getString(message));
        stopSelf();
    }

    private boolean closeCsv() {
        if (csv == null) {
            return true;
        }
        try {
            csv.close();
            return true;
        } catch (IOException failure) {
            Log.e("MANTA", "Unable to close the CSV file", failure);
            return false;
        } finally {
            csv = null;
        }
    }

    @Override
    public void onDestroy() {
        boolean finished = recording;
        long stoppedNs = SystemClock.elapsedRealtimeNanos();
        long durationNs = stoppedNs - startedNs;
        recording = false;
        if (microphone != null) {
            microphone.stop();
        }
        if (ultrasound != null) {
            ultrasound.stop();
        }
        handler.removeCallbacksAndMessages(null);
        if (ringtone != null) {
            ringtone.stop();
        }
        if (sensors != null) {
            if (watchingDynamicSensors) {
                sensors.unregisterDynamicSensorCallback(dynamicSensors);
            }
            sensors.unregisterListener(this);
            sensors.cancelTriggerSensor(triggers, null);
        }
        boolean saved = true;
        if (finished) {
            try {
                samples.writeMature(durationNs, csv);
                writeRow(stoppedNs, "session_end", ",,,", "", "");
            } catch (IOException failure) {
                Log.e("MANTA", "Unable to write remaining samples", failure);
                saved = false;
            }
        }
        saved &= closeCsv();
        if (wakeLock != null && wakeLock.isHeld()) {
            wakeLock.release();
        }
        stopForeground(STOP_FOREGROUND_REMOVE);
        if (finished) {
            if (!saved) {
                publish(getString(R.string.write_error));
            } else {
                int message = durationNs <= 2 * SampleWindow.TRIM_NS ? R.string.too_short : R.string.saved;
                publish(getString(message, filename));
            }
        }
        super.onDestroy();
    }
}
