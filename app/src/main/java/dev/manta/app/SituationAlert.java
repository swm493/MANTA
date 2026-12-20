package dev.manta.app;

import android.Manifest;
import android.app.KeyguardManager;
import android.app.NotificationChannel;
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
import android.os.Build;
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
import dev.manta.app.AlertPolicy.Situation;
import dev.manta.app.AlertPolicy.Visual;

/** Senses the phone's situation for a few seconds, then alerts in the way that suits it. */
final class SituationAlert implements SensorEventListener {
    // Allows time for the vibration and sound to finish.
    static final long OUTPUT_MS = 4_000;
    /** How soon to call deliver() again after it returns null. */
    static final long RETRY_MS = 500;
    // Without a limit, a missing sensor or constant shaking would lose the notification.
    private static final long MAX_EXTRA_SENSING_MS = 30_000;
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
    private SituationEstimator estimator = new SituationEstimator();
    private Ringtone ringtone;
    /** When to alert even if the situation is still uncertain, in elapsed real time. */
    private long deadline;

    SituationAlert(Context context, Handler handler) {
        this.context = context;
        this.handler = handler;
        sensors = context.getSystemService(SensorManager.class);
        power = context.getSystemService(PowerManager.class);
        wakeLock = power.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "MANTA:Alert");
        wakeLock.setReferenceCounted(false);
    }

    /** Whether the alert depends on motion. If not, the caller can call deliver() without start(). */
    boolean needsSensing() {
        return !phoneInUse();
    }

    private boolean phoneInUse() {
        return power.isInteractive() && !context.getSystemService(KeyguardManager.class).isKeyguardLocked();
    }

    /** Starts sensing. The caller calls deliver() after sensingMs. */
    void start(long sensingMs) {
        wakeLock.acquire(sensingMs + 5_000);
        deadline = SystemClock.elapsedRealtime() + sensingMs + MAX_EXTRA_SENSING_MS;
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

    /**
     * Stops sensing, then vibrates, plays a sound or wakes the screen, using only the given AlertPolicy methods.
     * Banners are left to the caller. While the situation is uncertain, keeps sensing and returns null instead.
     */
    Result deliver(int methods) {
        SharedPreferences settings = context.getSharedPreferences(AlertService.SETTINGS, Context.MODE_PRIVATE);
        // Checking use again here avoids alerting someone who has just unlocked the phone.
        boolean inUse = phoneInUse();
        Situation situation = inUse ? Situation.LOOKING : estimator.estimate(SystemClock.elapsedRealtimeNanos());
        if (situation == Situation.UNCERTAIN && SystemClock.elapsedRealtime() < deadline) {
            wakeLock.acquire(RETRY_MS + 5_000);
            return null;
        }
        deadline = 0;
        sensors.unregisterListener(this);
        boolean meeting = settings.getBoolean(AlertService.CALENDAR, false) && inMeeting();
        String situationName = label(R.array.situations, situation.ordinal());
        if (meeting) {
            situationName = context.getString(R.string.during_meeting, situationName);
        }
        Alert chosen = AlertPolicy.choose(situation, estimator.moving(), estimator.dark(), meeting)
                .using(methods);
        wakeLock.acquire(OUTPUT_MS + 5_000);
        int ringer = context.getSystemService(AudioManager.class).getRingerMode();
        int filter = context.getSystemService(NotificationManager.class).getCurrentInterruptionFilter();
        // Every restricting filter has a higher value than ALL; UNKNOWN is lower.
        Alert alert = chosen.limitedBy(
                filter > NotificationManager.INTERRUPTION_FILTER_ALL,
                ringer == AudioManager.RINGER_MODE_SILENT,
                ringer == AudioManager.RINGER_MODE_VIBRATE);
        if (alert.visual() == Visual.WAKE_SCREEN) {
            wakeScreen();
        }
        vibrate(alert.vibration());
        play(alert.sound());
        String result = context.getString(R.string.result, situationName,
                label(R.array.vibration_levels, alert.vibration()), label(R.array.sound_levels, alert.sound()),
                label(R.array.visuals, alert.visual().ordinal()));
        if (!inUse) {
            result += "\n" + context.getString(estimator.inTheOpen() ? R.string.in_the_open : R.string.enclosure_unknown)
                    + "\n" + estimator.readings();
        }
        return new Result(alert, situationName,
                alert.equals(chosen) ? result : result + "\n" + context.getString(R.string.limited));
    }

    /**
     * Plays the sound and vibration set for the channel, which the phone would have played had NotificationCatcher
     * not muted it. Leaves any sensing for another app running.
     */
    void playPhoneDefault(NotificationChannel channel) {
        int ringer = context.getSystemService(AudioManager.class).getRingerMode();
        if (ringer == AudioManager.RINGER_MODE_SILENT) {
            return;
        }
        wakeLock.acquire(OUTPUT_MS + 5_000);
        boolean hasSound = channel.getSound() != null;
        if (channel.shouldVibrate() || hasSound && ringer == AudioManager.RINGER_MODE_VIBRATE) {
            vibrate(vibrationOf(channel));
        }
        if (hasSound && ringer == AudioManager.RINGER_MODE_NORMAL) {
            play(channel.getSound(), 1);
        }
    }

    private static VibrationEffect vibrationOf(NotificationChannel channel) {
        if (Build.VERSION.SDK_INT >= 35 && channel.getVibrationEffect() != null) {
            return channel.getVibrationEffect();
        }
        long[] pattern = channel.getVibrationPattern();
        try {
            if (pattern != null) {
                return VibrationEffect.createWaveform(pattern, -1);
            }
        } catch (IllegalArgumentException invalid) {
            Log.w("MANTA", "Unusable vibration pattern", invalid);
        }
        return VibrationEffect.createWaveform(new long[]{0, 250, 250, 250}, -1);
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

    private void vibrate(int level) {
        VibrationEffect effect = switch (level) {
            case 1 -> VibrationEffect.createOneShot(150, 80);
            case 2 -> VibrationEffect.createWaveform(
                    new long[]{250, 150, 250}, new int[]{160, 0, 160}, -1);
            case 3 -> VibrationEffect.createWaveform(
                    new long[]{400, 150, 400, 150, 400}, new int[]{255, 0, 255, 0, 255}, -1);
            default -> null;
        };
        if (effect != null) {
            vibrate(effect);
        }
    }

    @SuppressWarnings("deprecation") // VibrationAttributes needs API 33.
    private void vibrate(VibrationEffect effect) {
        context.getSystemService(Vibrator.class).vibrate(effect, ALERT_AUDIO);
    }

    private void play(int level) {
        if (level != 0) {
            play(Settings.System.DEFAULT_NOTIFICATION_URI, level == 1 ? 0.3f : 0.7f);
        }
    }

    private void play(Uri sound, float volume) {
        if (ringtone != null) {
            ringtone.stop(); // Alerts that need no sensing can follow each other closely.
        }
        ringtone = RingtoneManager.getRingtone(context, sound);
        if (ringtone == null) {
            Log.w("MANTA", "Notification sound unavailable");
            return;
        }
        ringtone.setAudioAttributes(ALERT_AUDIO);
        ringtone.setVolume(Math.min(1, volume * notificationGain()));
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
