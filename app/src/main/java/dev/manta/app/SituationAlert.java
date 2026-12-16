package dev.manta.app;

import android.Manifest;
import android.app.NotificationManager;
import android.content.ContentUris;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.media.AudioAttributes;
import android.media.AudioDeviceInfo;
import android.media.AudioManager;
import android.media.Ringtone;
import android.media.RingtoneManager;
import android.net.Uri;
import android.os.Handler;
import android.os.PowerManager;
import android.os.SystemClock;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.provider.CalendarContract.Attendees;
import android.provider.CalendarContract.Events;
import android.provider.CalendarContract.Instances;
import android.provider.Settings;
import android.util.Log;

import dev.manta.app.AlertPolicy.Alert;
import dev.manta.app.AlertPolicy.Mode;
import dev.manta.app.AlertPolicy.Situation;
import dev.manta.app.AlertPolicy.Visual;

/** Senses the phone's situation for a few seconds, then alerts in the way that suits it. */
final class SituationAlert implements SensorEventListener {
    // Allows time for the vibration and sound to finish.
    static final long OUTPUT_MS = 4_000;
    private static final int SAMPLE_PERIOD_US = 20_000;
    // NotificationCatcher mutes everything played for USAGE_NOTIFICATION, including this app.
    private static final AudioAttributes ALERT_AUDIO = new AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build();

    record Result(Alert alert, String situation, String summary) {}

    private final Context context;
    private final Handler handler;
    private final SensorManager sensors;
    private final PowerManager power;
    private final PowerManager.WakeLock wakeLock;
    private SituationEstimator estimator;
    private Ringtone ringtone;

    SituationAlert(Context context, Handler handler) {
        this.context = context;
        this.handler = handler;
        sensors = context.getSystemService(SensorManager.class);
        power = context.getSystemService(PowerManager.class);
        wakeLock = power.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "MANTA:Alert");
        wakeLock.setReferenceCounted(false);
    }

    /** Starts sensing. The caller calls deliver() after sensingMs. */
    void start(long sensingMs) {
        wakeLock.acquire(sensingMs + OUTPUT_MS + 5_000);
        estimator = new SituationEstimator();
        register(Sensor.TYPE_LINEAR_ACCELERATION);
        register(Sensor.TYPE_GYROSCOPE);
        register(Sensor.TYPE_LIGHT);
    }

    private void register(int type) {
        Sensor sensor = sensors.getDefaultSensor(type);
        if (sensor == null || !sensors.registerListener(this, sensor, SAMPLE_PERIOD_US, handler)) {
            Log.w("MANTA", "Sensor unavailable: " + type);
        }
    }

    @Override
    public void onSensorChanged(SensorEvent event) {
        switch (event.sensor.getType()) {
            case Sensor.TYPE_LINEAR_ACCELERATION -> estimator.addAcceleration(event.timestamp, event.values);
            case Sensor.TYPE_GYROSCOPE -> estimator.addRotation(event.timestamp, event.values);
            case Sensor.TYPE_LIGHT -> estimator.setLight(event.values[0]);
            default -> { }
        }
    }

    @Override
    public void onAccuracyChanged(Sensor sensor, int accuracy) {
    }

    /** Stops sensing, then vibrates, plays a sound or wakes the screen. Banners are left to the caller. */
    Result deliver() {
        sensors.unregisterListener(this);
        SharedPreferences settings = context.getSharedPreferences(AlertService.SETTINGS, Context.MODE_PRIVATE);
        Mode mode = Mode.valueOf(settings.getString(AlertService.MODE, Mode.AUTO.name()));
        Mode fallback = Mode.valueOf(settings.getString(AlertService.FALLBACK, Mode.VIBRATE.name()));
        Situation situation = estimator.estimate(SystemClock.elapsedRealtimeNanos(), power.isInteractive());
        boolean meeting = settings.getBoolean(AlertService.CALENDAR, false) && inMeeting();
        int ringer = context.getSystemService(AudioManager.class).getRingerMode();
        Alert chosen = AlertPolicy.choose(mode, fallback, situation, meeting);
        int filter = context.getSystemService(NotificationManager.class).getCurrentInterruptionFilter();
        // Every restricting filter has a higher value than ALL; UNKNOWN is lower.
        Alert alert = chosen.limitedBy(
                filter > NotificationManager.INTERRUPTION_FILTER_ALL,
                ringer == AudioManager.RINGER_MODE_SILENT,
                ringer == AudioManager.RINGER_MODE_VIBRATE);

        String situationName = label(R.array.situations, situation.ordinal());
        if (meeting) {
            situationName = context.getString(R.string.during_meeting, situationName);
        }
        if (alert.visual() == Visual.WAKE_SCREEN) {
            wakeScreen();
        }
        vibrate(alert.vibration());
        play(alert.sound());
        String result = context.getString(R.string.result, situationName, label(R.array.modes, mode.ordinal()),
                label(R.array.vibration_levels, alert.vibration()), label(R.array.sound_levels, alert.sound()),
                label(R.array.visuals, alert.visual().ordinal()), estimator.readings());
        return new Result(alert, situationName,
                alert.equals(chosen) ? result : result + "\n" + context.getString(R.string.limited));
    }

    /** Treats any timed event the user is busy for and has not declined as a meeting. */
    private boolean inMeeting() {
        if (context.checkSelfPermission(Manifest.permission.READ_CALENDAR) != PackageManager.PERMISSION_GRANTED) {
            return false;
        }
        long now = System.currentTimeMillis();
        Uri.Builder uri = Instances.CONTENT_URI.buildUpon();
        ContentUris.appendId(uri, now);
        ContentUris.appendId(uri, now);
        String busy = Instances.END + ">" + now + " AND " + Events.ALL_DAY + "=0 AND " + Instances.VISIBLE + "=1"
                + " AND IFNULL(" + Events.AVAILABILITY + ",0)<>" + Events.AVAILABILITY_FREE
                + " AND IFNULL(" + Events.STATUS + ",1)<>" + Events.STATUS_CANCELED
                + " AND IFNULL(" + Events.SELF_ATTENDEE_STATUS + ",0)<>" + Attendees.ATTENDEE_STATUS_DECLINED;
        try (Cursor events = context.getContentResolver().query(
                uri.build(), new String[]{Instances.EVENT_ID}, busy, null, null)) {
            return events != null && events.getCount() > 0;
        } catch (RuntimeException failure) {
            Log.w("MANTA", "Calendar lookup failed", failure);
            return false;
        }
    }

    @SuppressWarnings("deprecation") // The replacement needs an activity shown over the lock screen.
    private void wakeScreen() {
        power.newWakeLock(PowerManager.SCREEN_BRIGHT_WAKE_LOCK | PowerManager.ACQUIRE_CAUSES_WAKEUP,
                "MANTA:Screen").acquire(5_000);
    }

    @SuppressWarnings("deprecation") // VibrationAttributes needs API 33.
    private void vibrate(int level) {
        VibrationEffect effect = switch (level) {
            case 1 -> VibrationEffect.createOneShot(150, 80);
            case 2 -> VibrationEffect.createWaveform(
                    new long[]{250, 150, 250}, new int[]{160, 0, 160}, -1);
            default -> null;
        };
        if (effect != null) {
            context.getSystemService(Vibrator.class).vibrate(effect, ALERT_AUDIO);
        }
    }

    private void play(int level) {
        if (level == 0) {
            return;
        }
        ringtone = RingtoneManager.getRingtone(context, Settings.System.DEFAULT_NOTIFICATION_URI);
        if (ringtone == null) {
            Log.w("MANTA", "No default notification sound");
            return;
        }
        ringtone.setAudioAttributes(ALERT_AUDIO);
        ringtone.setVolume(Math.min(1, (level == 1 ? 0.3f : 0.7f) * notificationGain()));
        ringtone.play();
    }

    /** Scales the ring volume, which this app plays at, to the user's notification volume. */
    private float notificationGain() {
        AudioManager audio = context.getSystemService(AudioManager.class);
        float decibels = speakerDecibels(audio, AudioManager.STREAM_NOTIFICATION)
                - speakerDecibels(audio, AudioManager.STREAM_RING);
        return (float) Math.pow(10, decibels / 20);
    }

    private static float speakerDecibels(AudioManager audio, int stream) {
        return audio.getStreamVolumeDb(stream, audio.getStreamVolume(stream), AudioDeviceInfo.TYPE_BUILTIN_SPEAKER);
    }

    private String label(int array, int index) {
        return context.getResources().getStringArray(array)[index];
    }

    void close() {
        sensors.unregisterListener(this);
        if (ringtone != null) {
            ringtone.stop();
        }
        if (wakeLock.isHeld()) {
            wakeLock.release();
        }
    }
}
