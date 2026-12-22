package dev.manta.app;

import android.app.KeyguardManager;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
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
import android.provider.Settings;
import android.util.Log;

import java.util.HashMap;
import java.util.Map;

import dev.manta.app.AlertPolicy.Alert;

/** Vibrates and lights the screen wherever the phone is, then rings once, only if nobody reacts. */
final class SituationAlert implements SensorEventListener {
    // Allows time for the vibration, the wait and the sound to finish.
    static final long OUTPUT_MS = 10_000;
    // Time to feel the vibration, which takes 1.15 s, and reach for the phone (user, 2026-12-23).
    private static final long SOUND_WAIT_MS = 5_000;
    private static final int SAMPLE_PERIOD_US = 20_000;
    // A person cannot react sooner, so the screen was already turning off before the alert.
    private static final long TOO_SOON_MS = 1_000;
    // Longer than most notification sounds. The alarm volume goes back to the user's after this.
    private static final long LOUD_MS = 5_000;
    private static final String ALARM_BEFORE = "alarmBefore";
    private static final String ALARM_RAISED = "alarmRaised";
    // NotificationCatcher mutes everything played for USAGE_NOTIFICATION, including this app.
    private static final AudioAttributes ALERT_AUDIO = new AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build();

    /** The decision holds what DemoLink shows on the laptop. */
    record Result(boolean inUse, String summary, Map<String, Object> decision) {}

    private final Context context;
    private final Handler handler;
    private final PowerManager power;
    private final PowerManager.WakeLock wakeLock;
    private final PowerManager.WakeLock screenLock;
    private final SensorManager sensors;
    private MotionChange motion;
    private Ringtone ringtone;
    private final Runnable vibrate = this::vibrateUnlessInUse;
    private final Runnable ring = this::ringUnlessInUse;
    private final Runnable restoreAlarm = this::restoreAlarm;
    private final AudioManager audio;
    private final SharedPreferences settings;
    private final boolean counted;
    private boolean countable;
    private boolean watching;
    private boolean vibrated;
    private boolean rang;
    private long alertedAt;
    /** The screen is lit, so the power button turns it off. */
    private final BroadcastReceiver reaction = new BroadcastReceiver() {
        @Override
        public void onReceive(Context receiving, Intent intent) {
            if (!Intent.ACTION_SCREEN_OFF.equals(intent.getAction())) {
                noticed("unlocked");
            } else if (SystemClock.elapsedRealtime() - alertedAt >= TOO_SOON_MS) {
                noticed("button");
            }
        }
    };

    /** Counts what came of each alert if asked, which the test alerts are not. */
    SituationAlert(Context context, Handler handler, boolean counted) {
        this.counted = counted;
        this.context = context;
        this.handler = handler;
        power = context.getSystemService(PowerManager.class);
        wakeLock = power.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "MANTA:Alert");
        wakeLock.setReferenceCounted(false);
        screenLock = screenLock();
        sensors = context.getSystemService(SensorManager.class);
        audio = context.getSystemService(AudioManager.class);
        settings = context.getSharedPreferences(AlertService.SETTINGS, Context.MODE_PRIVATE);
        restoreAlarm(); // The app may have been killed during a sound.
    }

    void stayAwake(long ms) {
        wakeLock.acquire(ms + 5_000);
    }

    private boolean phoneInUse() {
        return power.isInteractive() && !context.getSystemService(KeyguardManager.class).isKeyguardLocked();
    }

    /** Whether the sound is still to come or playing. Another vibration would drown it. */
    boolean waiting() {
        return watching || rang && ringtone != null && ringtone.isPlaying();
    }

    /**
     * Alerts using only the given AlertPolicy methods. If a sound may follow, first measures how the phone moves.
     * Banners are left to the caller.
     */
    Result deliver(int methods) {
        stopWaiting();
        stayAwake(OUTPUT_MS);
        boolean inUse = phoneInUse();
        Alert chosen = AlertPolicy.choose(inUse).using(methods);
        int ringer = audio.getRingerMode();
        int filter = context.getSystemService(NotificationManager.class).getCurrentInterruptionFilter();
        // Every restricting filter has a higher value than ALL; UNKNOWN is lower.
        boolean doNotDisturb = filter > NotificationManager.INTERRUPTION_FILTER_ALL;
        Alert alert = chosen.limitedBy(doNotDisturb, ringer == AudioManager.RINGER_MODE_SILENT,
                ringer == AudioManager.RINGER_MODE_VIBRATE
                        || audio.getStreamVolume(AudioManager.STREAM_NOTIFICATION) == 0);
        // Without vibration there is nothing to react to, and without sound nothing depends on a reaction.
        boolean waits = alert.vibration() > 0 && alert.sound();
        alertedAt = SystemClock.elapsedRealtime();
        rang = false;
        if (alert.sound()) {
            countable = counted && waits; // Without vibration the two answers cannot be compared.
            count(AlertCounts.ALERTS);
            watching = true;
            vibrated = false;
        }
        if (waits) {
            measureMotion();
            handler.postDelayed(vibrate, MotionChange.BEFORE_MS);
        } else if (alert.sound()) {
            handler.post(ring);
        } else if (alert.vibration() > 0) {
            vibrate(alert.vibration());
            wakeScreen();
        }

        String summary = context.getString(R.string.result,
                context.getString(inUse ? R.string.in_use : R.string.not_in_use), percent(alert.vibration()));
        if (waits) {
            summary += "\n" + context.getString(R.string.sound_waits, SOUND_WAIT_MS / 1_000);
        }
        if (!alert.equals(chosen)) {
            summary += "\n" + context.getString(R.string.limited);
        }
        Map<String, Object> decision = new HashMap<>();
        decision.put("situation", inUse ? "LOOKING" : "ALERTING");
        decision.put("ambient", null); // Always sent: the page tells shares from old levels by it.
        decision.put("methods", methods);
        decision.put("ringer", ringer);
        decision.put("doNotDisturb", doNotDisturb);
        decision.put("planned", levels(AlertPolicy.choose(inUse), inUse));
        decision.put("alert", levels(alert, inUse));
        decision.put("soundWaits", alert.sound());
        decision.put("beforeMs", waits ? MotionChange.BEFORE_MS : 0);
        decision.put("waitMs", waits ? SOUND_WAIT_MS : 0);
        return new Result(inUse, summary, decision);
    }

    private void measureMotion() {
        motion = new MotionChange();
        Sensor acceleration = sensors.getDefaultSensor(Sensor.TYPE_ACCELEROMETER);
        if (acceleration == null || !sensors.registerListener(this, acceleration, SAMPLE_PERIOD_US, handler)) {
            Log.w("MANTA", "Acceleration unavailable");
        }
    }

    @Override
    public void onSensorChanged(SensorEvent event) {
        String change = motion.add(event.timestamp, event.values);
        if (change != null) {
            noticed(change);
        }
    }

    @Override
    public void onAccuracyChanged(Sensor sensor, int accuracy) {
    }

    /** Only called when a sound may follow, which asks for the full vibration. */
    private void vibrateUnlessInUse() {
        alertedAt = SystemClock.elapsedRealtime();
        if (phoneInUse()) {
            noticed("unlocked");
            return;
        }
        vibrated = true;
        IntentFilter reactions = new IntentFilter(Intent.ACTION_SCREEN_OFF);
        reactions.addAction(Intent.ACTION_USER_PRESENT);
        context.registerReceiver(reaction, reactions);
        motion.vibrationStarts(SystemClock.elapsedRealtimeNanos());
        vibrate(AlertPolicy.choose(false).vibration());
        wakeScreen();
        handler.postDelayed(ring, SOUND_WAIT_MS);
    }

    private void ringUnlessInUse() {
        if (phoneInUse()) {
            noticed("unlocked");
            return;
        }
        stopWaiting(); // Nothing depends on a reaction after the sound.
        if (vibrated) {
            Log.i("MANTA", "No reaction, " + motion.readings());
        }
        rang = true;
        play(Settings.System.DEFAULT_NOTIFICATION_URI, (int) Math.round(
                AlertPolicy.SOUND_VOLUME * audio.getStreamMaxVolume(AudioManager.STREAM_NOTIFICATION)));
        wakeScreen();
        report(context.getString(R.string.rang, percent(AlertPolicy.SOUND_VOLUME)));
        DemoLink.send(context, "sound", "",
                Map.of("rang", true, "sound", AlertPolicy.SOUND_VOLUME, "seconds", secondsSinceAlert(),
                        "motion", vibrated ? motion.evidence() : Map.of()));
    }

    /** Someone reacted before the sound, so it is no longer needed. The demo page knows what each reaction means. */
    void noticed(String how) {
        if (!watching) {
            return;
        }
        stopWaiting();
        count(AlertCounts.BEFORE_SOUND);
        report(context.getString(R.string.noticed));
        Log.i("MANTA", "Reaction: " + how + (vibrated ? ", " + motion.readings() : ""));
        DemoLink.send(context, "sound", "",
                Map.of("rang", false, "motion", vibrated ? motion.evidence() : Map.of()));
        DemoLink.send(context, "reaction", "", Map.of("seconds", secondsSinceAlert(), "how", how));
    }

    private double secondsSinceAlert() {
        return (SystemClock.elapsedRealtime() - alertedAt) / 1_000.0;
    }

    private void count(String outcome) {
        if (countable) {
            AlertCounts.add(context, outcome);
        }
    }

    private static void report(String outcome) {
        Log.i("MANTA", outcome.replace('\n', ' '));
        AlertService.publish(AlertService.status + "\n" + outcome);
    }

    private void stopWaiting() {
        if (watching && vibrated) {
            context.unregisterReceiver(reaction);
        }
        watching = false;
        sensors.unregisterListener(this);
        handler.removeCallbacks(vibrate);
        handler.removeCallbacks(ring);
    }

    private static Map<String, Object> levels(Alert alert, boolean inUse) {
        return Map.of("vibration", alert.vibration(), "sound", alert.sound() ? AlertPolicy.SOUND_VOLUME : 0,
                "visual", inUse ? "BANNER" : alert.vibration() > 0 || alert.sound() ? "WAKE_SCREEN" : "NONE");
    }

    /**
     * Plays the sound and vibration set for the channel, which the phone would have played had NotificationCatcher
     * not muted it. Leaves any wait for another app running.
     */
    void playPhoneDefault(NotificationChannel channel) {
        int ringer = audio.getRingerMode();
        if (ringer == AudioManager.RINGER_MODE_SILENT) {
            return;
        }
        wakeLock.acquire(OUTPUT_MS + 5_000);
        boolean hasSound = channel.getSound() != null;
        if (channel.shouldVibrate() || hasSound && ringer == AudioManager.RINGER_MODE_VIBRATE) {
            vibrate(vibrationOf(channel));
        }
        if (hasSound && ringer == AudioManager.RINGER_MODE_NORMAL) {
            play(channel.getSound(), audio.getStreamVolume(AudioManager.STREAM_NOTIFICATION));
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

    @SuppressWarnings("deprecation") // The replacement needs an activity shown over the lock screen.
    private PowerManager.WakeLock screenLock() {
        PowerManager.WakeLock lock = power.newWakeLock(
                PowerManager.SCREEN_BRIGHT_WAKE_LOCK | PowerManager.ACQUIRE_CAUSES_WAKEUP, "MANTA:Screen");
        lock.setReferenceCounted(false);
        return lock;
    }

    /** Longer than the wait, or the screen going dark by itself would look like the power button. */
    private void wakeScreen() {
        screenLock.acquire(SOUND_WAIT_MS + 3_000);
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

    /** Plays as loud as the notification volume would be at the given step. */
    private void play(Uri sound, int step) {
        stopSound(); // Alerts can follow each other closely.
        ringtone = RingtoneManager.getRingtone(context, sound);
        if (ringtone == null) {
            Log.w("MANTA", "Notification sound unavailable");
            return;
        }
        double target = speakerDecibels(AudioManager.STREAM_NOTIFICATION, step);
        double ring = speakerDecibels(AudioManager.STREAM_RING, audio.getStreamVolume(AudioManager.STREAM_RING));
        double alarm = speakerDecibels(AudioManager.STREAM_ALARM, audio.getStreamVolume(AudioManager.STREAM_ALARM));
        // An app can only turn a sound down, so it needs a stream that is loud enough.
        if (Math.max(ring, alarm) < target) {
            alarm = raiseAlarm(target);
        }
        ringtone.setAudioAttributes(alarm > ring
                ? new AudioAttributes.Builder(ALERT_AUDIO).setUsage(AudioAttributes.USAGE_ALARM).build() : ALERT_AUDIO);
        ringtone.setVolume((float) Math.min(1, Math.pow(10, (target - Math.max(ring, alarm)) / 20)));
        ringtone.play();
    }

    /** Returns the new alarm volume in decibels. */
    private double raiseAlarm(double target) {
        int before = audio.getStreamVolume(AudioManager.STREAM_ALARM);
        int raised = before;
        while (raised < audio.getStreamMaxVolume(AudioManager.STREAM_ALARM)
                && speakerDecibels(AudioManager.STREAM_ALARM, raised) < target) {
            raised++;
        }
        // Written at once, because it must outlive a crash.
        settings.edit().putInt(ALARM_BEFORE, before).putInt(ALARM_RAISED, raised).commit();
        audio.setStreamVolume(AudioManager.STREAM_ALARM, raised, 0);
        handler.postDelayed(restoreAlarm, LOUD_MS);
        return speakerDecibels(AudioManager.STREAM_ALARM, raised);
    }

    private void restoreAlarm() {
        handler.removeCallbacks(restoreAlarm);
        // Any other volume is one the user has set since.
        if (audio.getStreamVolume(AudioManager.STREAM_ALARM) == settings.getInt(ALARM_RAISED, -1)) {
            audio.setStreamVolume(AudioManager.STREAM_ALARM, settings.getInt(ALARM_BEFORE, 0), 0);
        }
        settings.edit().remove(ALARM_BEFORE).remove(ALARM_RAISED).apply();
    }

    private void stopSound() {
        if (ringtone != null) {
            ringtone.stop();
        }
        restoreAlarm();
    }

    private double speakerDecibels(int stream, int index) {
        return AlertPolicy.volumeDecibels(index,
                audio.getStreamVolumeDb(stream, index, AudioDeviceInfo.TYPE_BUILTIN_SPEAKER));
    }

    private String percent(double share) {
        return share == 0 ? context.getString(R.string.off) : Math.round(100 * share) + "%";
    }

    void close() {
        stopWaiting();
        stopSound();
        if (wakeLock.isHeld()) {
            wakeLock.release();
        }
    }
}
