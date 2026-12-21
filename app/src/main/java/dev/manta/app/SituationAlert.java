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

import java.io.BufferedInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.HashMap;
import java.util.Map;

import dev.manta.app.AlertPolicy.Alert;
import dev.manta.app.AlertPolicy.Situation;
import dev.manta.app.AlertPolicy.Visual;
import dev.manta.app.PlaceNetwork.Chances;

/** Senses the phone's situation for a few seconds, then alerts in the way that suits it. */
final class SituationAlert implements SensorEventListener {
    // Allows time for the vibration and sound to finish.
    static final long OUTPUT_MS = 7_000;
    // Time to feel the vibration, which takes 1.15 s, and turn the screen on.
    private static final long SOUND_WAIT_MS = 3_000;
    /** How soon to call deliver() again after it returns null. */
    static final long RETRY_MS = 500;
    // Often enough for the laptop to draw the motion as it happens.
    private static final long PROGRESS_MS = 200;
    // Without a limit, a missing sensor or constant shaking would lose the notification.
    private static final long MAX_EXTRA_SENSING_MS = 30_000;
    private static final int SAMPLE_PERIOD_US = 20_000;
    // NotificationCatcher mutes everything played for USAGE_NOTIFICATION, including this app.
    private static final AudioAttributes ALERT_AUDIO = new AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build();

    /** The decision holds what DemoLink shows on the laptop. */
    record Result(Alert alert, String situation, String summary, Map<String, Object> decision) {}

    private final Context context;
    private final Handler handler;
    private final SensorManager sensors;
    private final PowerManager power;
    private final PowerManager.WakeLock wakeLock;
    private final PlaceNetwork network;
    private SituationEstimator estimator = new SituationEstimator();
    private AmbientSound ambient;
    private Ringtone ringtone;
    /** When to alert even if the situation is still uncertain, in elapsed real time. */
    private long deadline;
    private final Runnable progress = this::showProgress;
    private final Runnable lateSound = this::ringUnlessNoticed;
    private float lateVolume;

    SituationAlert(Context context, Handler handler) {
        this.context = context;
        this.handler = handler;
        sensors = context.getSystemService(SensorManager.class);
        power = context.getSystemService(PowerManager.class);
        wakeLock = power.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "MANTA:Alert");
        wakeLock.setReferenceCounted(false);
        try (InputStream weights = new BufferedInputStream(context.getResources().openRawResource(R.raw.place_network))) {
            network = new PlaceNetwork(weights);
        } catch (IOException damaged) {
            throw new UncheckedIOException(damaged);
        }
    }

    /** Whether the alert depends on motion. If not, the caller can call deliver() without start(). */
    boolean needsSensing() {
        return !phoneInUse();
    }

    private boolean phoneInUse() {
        return power.isInteractive() && !context.getSystemService(KeyguardManager.class).isKeyguardLocked();
    }

    /** Null while there are not enough readings. */
    private Chances judge() {
        float[][] motion = motion();
        return motion == null || Double.isNaN(estimator.facing()) ? null
                : network.judge(motion, estimator.lux(), estimator.facing());
    }

    private float[][] motion() {
        return estimator.motion(network.seconds, PlaceNetwork.RATE_HZ, SystemClock.elapsedRealtimeNanos());
    }

    /** Sends what the CNN reads, so that the laptop can draw it. Its answers go out only when deliver() asks for them. */
    private void showProgress() {
        float[][] motion = motion();
        if (motion != null) {
            DemoLink.send(context, "judging", "", Map.of("rateHz", PlaceNetwork.RATE_HZ,
                    "accelerations", lengths(motion, 0), "rotations", lengths(motion, 3)));
        }
        handler.postDelayed(progress, PROGRESS_MS);
    }

    /** Length of the vector in rows first to first + 2 at each time, rounded to keep the message short. */
    private static double[] lengths(float[][] motion, int first) {
        double[] lengths = new double[motion[first].length];
        for (int i = 0; i < lengths.length; i++) {
            lengths[i] = Math.round(1e4 * Math.hypot(Math.hypot(motion[first][i], motion[first + 1][i]),
                    motion[first + 2][i])) / 1e4;
        }
        return lengths;
    }

    private static Map<String, Object> shares(Chances chances) {
        return Map.of("held", chances.held(), "outside", chances.outside(), "inside", chances.inside(),
                "sure", Chances.SURE);
    }

    /** Starts sensing. The caller calls deliver() after sensingMs. */
    void start(long sensingMs) {
        wakeLock.acquire(sensingMs + 5_000);
        deadline = SystemClock.elapsedRealtime() + sensingMs + MAX_EXTRA_SENSING_MS;
        estimator = new SituationEstimator();
        register(Sensor.TYPE_LINEAR_ACCELERATION);
        register(Sensor.TYPE_GYROSCOPE);
        register(Sensor.TYPE_LIGHT);
        register(Sensor.TYPE_GRAVITY);
        ambient = AmbientSound.start(context);
        if (!DemoLink.address(context).isEmpty()) {
            handler.postDelayed(progress, PROGRESS_MS);
        }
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
            case Sensor.TYPE_GRAVITY -> estimator.setGravity(event.values);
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
        Chances chances = inUse ? null : judge();
        Situation situation = inUse ? Situation.LOOKING
                : chances == null ? Situation.UNCERTAIN : chances.situation();
        if (situation == Situation.UNCERTAIN && SystemClock.elapsedRealtime() < deadline) {
            wakeLock.acquire(RETRY_MS + 5_000);
            if (chances != null) {
                // Older logs hold answers made only for drawing, which the page tells apart by the missing key.
                DemoLink.send(context, "judging", "", Map.of("checked", shares(chances)));
            }
            return null;
        }
        deadline = 0;
        handler.removeCallbacks(progress);
        sensors.unregisterListener(this);
        double noise = ambient == null || inUse ? Double.NaN : ambient.dbfs();
        stopListening(); // Before the alert, so that it does not hear itself.
        boolean meeting = settings.getBoolean(AlertService.CALENDAR, false) && inMeeting();
        String situationName = label(R.array.situations, situation.ordinal());
        if (meeting) {
            situationName = context.getString(R.string.during_meeting, situationName);
        }
        double acceleration = estimator.accelerationRms();
        Alert planned = AlertPolicy.choose(situation, acceleration, noise, estimator.dark(), false);
        Alert chosen = AlertPolicy.choose(situation, acceleration, noise, estimator.dark(), meeting)
                .using(methods);
        wakeLock.acquire(OUTPUT_MS + 5_000);
        int ringer = context.getSystemService(AudioManager.class).getRingerMode();
        int filter = context.getSystemService(NotificationManager.class).getCurrentInterruptionFilter();
        // Every restricting filter has a higher value than ALL; UNKNOWN is lower.
        Alert alert = chosen.limitedBy(
                filter > NotificationManager.INTERRUPTION_FILTER_ALL,
                ringer == AudioManager.RINGER_MODE_SILENT,
                ringer == AudioManager.RINGER_MODE_VIBRATE);
        boolean soundWaits = AlertPolicy.soundWaits(situation, alert, power.isInteractive());
        if (situation != Situation.INSIDE && handler.hasCallbacks(lateSound)) {
            endWait(false); // The phone has left the pocket since the last alert.
        }
        if (alert.visual() == Visual.WAKE_SCREEN) {
            wakeScreen();
        }
        vibrate(alert.vibration());
        if (soundWaits) {
            lateVolume = (float) alert.sound();
            // A steady stream of alerts must not keep putting the sound off.
            if (!handler.hasCallbacks(lateSound)) {
                handler.postDelayed(lateSound, SOUND_WAIT_MS);
            }
        } else if (alert.sound() > 0) {
            play(Settings.System.DEFAULT_NOTIFICATION_URI, (float) alert.sound());
        }
        String result = context.getString(R.string.result, situationName,
                percent(alert.vibration()), percent(alert.sound()),
                label(R.array.visuals, alert.visual().ordinal()));
        if (soundWaits) {
            result += "\n" + context.getString(R.string.sound_waits, SOUND_WAIT_MS / 1_000);
        }
        if (!inUse) {
            if (chances != null) {
                result += "\n" + context.getString(R.string.chances, Math.round(100 * chances.held()),
                        Math.round(100 * chances.outside()), Math.round(100 * chances.inside()));
            }
            result += "\n" + estimator.readings() + "\n" + (Double.isNaN(noise) ? context.getString(R.string.noise_unknown)
                    : context.getString(R.string.noise, noise));
        }
        Map<String, Object> decision = decision(situation, chances, noise, meeting, methods, ringer, filter, planned,
                alert);
        decision.put("soundWaits", soundWaits);
        return new Result(alert, situationName,
                alert.equals(chosen) ? result : result + "\n" + context.getString(R.string.limited), decision);
    }

    private void ringUnlessNoticed() {
        boolean ring = !power.isInteractive();
        if (ring) {
            play(Settings.System.DEFAULT_NOTIFICATION_URI, lateVolume);
        }
        endWait(ring);
    }

    private void endWait(boolean rang) {
        handler.removeCallbacks(lateSound);
        Log.i("MANTA", rang ? "No reaction, so the sound played" : "Noticed, so no sound");
        DemoLink.send(context, "sound", "", Map.of("rang", rang));
    }

    private Map<String, Object> decision(Situation situation, Chances chances, double noise,
            boolean meeting, int methods, int ringer, int filter, Alert planned, Alert alert) {
        Map<String, Object> decision = new HashMap<>();
        decision.put("situation", situation.name());
        decision.put("ambient", known(noise)); // Always sent: the page tells shares from old levels by it.
        if (situation != Situation.LOOKING) {
            decision.put("acceleration", known(estimator.accelerationRms()));
            decision.put("rotation", known(estimator.rotationRms()));
            decision.put("lux", known(estimator.lux()));
            decision.put("dark", estimator.dark());
            if (chances != null) {
                decision.put("chances", shares(chances));
            }
        }
        decision.put("meeting", meeting);
        decision.put("methods", methods);
        decision.put("ringer", ringer);
        decision.put("doNotDisturb", filter > NotificationManager.INTERRUPTION_FILTER_ALL);
        decision.put("planned", levels(planned));
        decision.put("alert", levels(alert));
        return decision;
    }

    private static Map<String, Object> levels(Alert alert) {
        return Map.of("vibration", alert.vibration(), "sound", alert.sound(), "visual", alert.visual().name());
    }

    /** JSON has no NaN. */
    private static Double known(double value) {
        return Double.isNaN(value) ? null : value;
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

    private void vibrate(double strength) {
        if (strength > 0) {
            int amplitude = (int) Math.round(strength * 255);
            vibrate(VibrationEffect.createWaveform(
                    new long[]{500, 150, 500}, new int[]{amplitude, 0, amplitude}, -1));
        }
    }

    @SuppressWarnings("deprecation") // VibrationAttributes needs API 33.
    private void vibrate(VibrationEffect effect) {
        context.getSystemService(Vibrator.class).vibrate(effect, ALERT_AUDIO);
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
        double decibels = speakerDecibels(audio, AudioManager.STREAM_NOTIFICATION)
                - speakerDecibels(audio, AudioManager.STREAM_RING);
        return (float) Math.pow(10, decibels / 20);
    }

    private static double speakerDecibels(AudioManager audio, int stream) {
        int index = audio.getStreamVolume(stream);
        return AlertPolicy.volumeDecibels(index,
                audio.getStreamVolumeDb(stream, index, AudioDeviceInfo.TYPE_BUILTIN_SPEAKER));
    }

    private String percent(double share) {
        return share == 0 ? context.getString(R.string.off) : Math.round(100 * share) + "%";
    }

    private void stopListening() {
        if (ambient != null) {
            ambient.stop();
            ambient = null;
        }
    }

    private String label(int array, int index) {
        return context.getResources().getStringArray(array)[index];
    }

    void close() {
        handler.removeCallbacks(progress);
        handler.removeCallbacks(lateSound);
        sensors.unregisterListener(this);
        stopListening();
        if (ringtone != null) {
            ringtone.stop();
        }
        if (wakeLock.isHeld()) {
            wakeLock.release();
        }
    }
}
