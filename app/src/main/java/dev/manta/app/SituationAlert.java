package dev.manta.app;

import android.Manifest;
import android.app.KeyguardManager;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.content.BroadcastReceiver;
import android.content.ContentUris;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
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

import java.util.HashMap;
import java.util.Map;

import dev.manta.app.AlertPolicy.Alert;

/** Vibrates at once wherever the phone is, then rings once, growing louder, only if nobody reacts. */
final class SituationAlert implements SensorEventListener {
    // Allows time for the vibration, the wait and the sound to finish.
    static final long OUTPUT_MS = 9_000;
    // Time to feel the vibration, which takes 1.15 s, and turn the screen on.
    private static final long SOUND_WAIT_MS = 3_000;
    // One growing sound suits a near or a far listener, and ends soon for someone who ignores it on purpose.
    private static final long RING_MS = 5_000;
    private static final long RISE_STEP_MS = 100;
    // An app may light the screen as it posts, sooner than a person can.
    private static final long TOO_SOON_MS = 500;
    // A later reaction no longer counts as an answer to the alert.
    private static final long ANSWER_MS = 30_000;
    // The microphone hears the motor until about 0.3 s after it stops (P1's phone, 2026-12-22). AmbientSound needs the
    // rest of the wait.
    private static final long VIBRATION_HEARD_MS = 1_500;
    // NotificationCatcher mutes everything played for USAGE_NOTIFICATION, including this app.
    private static final AudioAttributes ALERT_AUDIO = new AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build();

    /** The decision holds what DemoLink shows on the laptop. */
    record Result(boolean inUse, String summary, Map<String, Object> decision) {}

    private final Context context;
    private final Handler handler;
    private final SensorManager sensors;
    private final PowerManager power;
    private final PowerManager.WakeLock wakeLock;
    private AmbientSound ambient;
    private double lux;
    private Ringtone ringtone;
    private final Runnable listen = this::listen;
    private final Runnable ring = this::ringUnlessInUse;
    private final Runnable rise = this::rise;
    private final boolean counted;
    private boolean countable;
    private boolean watching;
    private boolean rang;
    private long alertedAt;
    private long rangAt;
    private double firstVolume;
    private double outputGain;
    /** Turning the screen on or unlocking shows that someone noticed. */
    private final BroadcastReceiver reaction = new BroadcastReceiver() {
        @Override
        public void onReceive(Context receiving, Intent intent) {
            if (!Intent.ACTION_SCREEN_ON.equals(intent.getAction())
                    || SystemClock.elapsedRealtime() - alertedAt >= TOO_SOON_MS) {
                noticed();
            }
        }
    };

    /** Counts what came of each alert if asked, which the test alerts are not. */
    SituationAlert(Context context, Handler handler, boolean counted) {
        this.counted = counted;
        this.context = context;
        this.handler = handler;
        sensors = context.getSystemService(SensorManager.class);
        power = context.getSystemService(PowerManager.class);
        wakeLock = power.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "MANTA:Alert");
        wakeLock.setReferenceCounted(false);
    }

    void stayAwake(long ms) {
        wakeLock.acquire(ms + 5_000);
    }

    private boolean phoneInUse() {
        return power.isInteractive() && !context.getSystemService(KeyguardManager.class).isKeyguardLocked();
    }

    /** Measures light and sound around, once the vibration no longer drowns them. */
    private void listen() {
        Sensor light = sensors.getDefaultSensor(Sensor.TYPE_LIGHT);
        if (light == null || !sensors.registerListener(this, light, SensorManager.SENSOR_DELAY_FASTEST, handler)) {
            Log.w("MANTA", "Light sensor unavailable");
        }
        ambient = AmbientSound.start(context);
    }

    @Override
    public void onSensorChanged(SensorEvent event) {
        lux = event.values[0];
    }

    @Override
    public void onAccuracyChanged(Sensor sensor, int accuracy) {
    }

    /** Whether the sound is still to come or playing. */
    boolean waiting() {
        return handler.hasCallbacks(ring) || handler.hasCallbacks(rise);
    }

    /** Vibrates using only the given AlertPolicy methods, and gets ready to ring. Banners are left to the caller. */
    Result deliver(int methods) {
        stopWaiting();
        stayAwake(OUTPUT_MS);
        boolean inUse = phoneInUse();
        boolean meeting = context.getSharedPreferences(AlertService.SETTINGS, Context.MODE_PRIVATE)
                .getBoolean(AlertService.CALENDAR, false) && inMeeting();
        Alert chosen = AlertPolicy.choose(inUse, meeting).using(methods);
        int ringer = context.getSystemService(AudioManager.class).getRingerMode();
        int filter = context.getSystemService(NotificationManager.class).getCurrentInterruptionFilter();
        // Every restricting filter has a higher value than ALL; UNKNOWN is lower.
        boolean doNotDisturb = filter > NotificationManager.INTERRUPTION_FILTER_ALL;
        Alert alert = chosen.limitedBy(doNotDisturb, ringer == AudioManager.RINGER_MODE_SILENT,
                ringer == AudioManager.RINGER_MODE_VIBRATE);
        vibrate(alert.vibration());
        // Without vibration there is nothing to react to, so it only waits for the measurement.
        long wait = alert.vibration() > 0 ? SOUND_WAIT_MS : VIBRATION_HEARD_MS;
        alertedAt = SystemClock.elapsedRealtime();
        rang = false;
        if (alert.sound()) {
            countable = counted && alert.vibration() > 0; // Without vibration the two answers cannot be compared.
            count(AlertCounts.ALERTS);
            watching = true;
            IntentFilter reactions = new IntentFilter(Intent.ACTION_SCREEN_ON);
            reactions.addAction(Intent.ACTION_USER_PRESENT);
            context.registerReceiver(reaction, reactions);
            lux = Double.NaN;
            handler.postDelayed(listen, wait - VIBRATION_HEARD_MS);
            handler.postDelayed(ring, wait);
        }

        String state = context.getString(inUse ? R.string.in_use : R.string.not_in_use);
        String summary = context.getString(R.string.result,
                meeting ? context.getString(R.string.during_meeting, state) : state, percent(alert.vibration()));
        if (alert.sound()) {
            summary += "\n" + context.getString(R.string.sound_waits, wait / 1_000.0);
        }
        if (!alert.equals(chosen)) {
            summary += "\n" + context.getString(R.string.limited);
        }
        Map<String, Object> decision = new HashMap<>();
        decision.put("situation", inUse ? "LOOKING" : "ALERTING");
        decision.put("ambient", null); // Always sent: the page tells shares from old levels by it.
        decision.put("meeting", meeting);
        decision.put("methods", methods);
        decision.put("ringer", ringer);
        decision.put("doNotDisturb", doNotDisturb);
        decision.put("planned", levels(AlertPolicy.choose(inUse, meeting), inUse));
        decision.put("alert", levels(alert, inUse));
        decision.put("soundWaits", alert.sound());
        return new Result(inUse, summary, decision);
    }

    private void ringUnlessInUse() {
        if (phoneInUse()) {
            noticed();
            return;
        }
        double noise = ambient == null ? Double.NaN : ambient.dbfs();
        double volume = AlertPolicy.volume(noise, lux);
        stopListening(); // Before the sound, so that it does not hear itself.
        rang = true;
        firstVolume = volume;
        rangAt = SystemClock.elapsedRealtime();
        if (play(Settings.System.DEFAULT_NOTIFICATION_URI, volume)) {
            ringtone.setLooping(true);
            handler.postDelayed(rise, RISE_STEP_MS);
        }
        report(context.getString(R.string.rang, percent(volume), percent(AlertPolicy.LOUDEST)) + "\n"
                + (Double.isNaN(lux) ? "" : context.getString(R.string.light, lux) + " · ")
                + (Double.isNaN(noise) ? context.getString(R.string.noise_unknown)
                        : context.getString(R.string.noise, noise)));
        Map<String, Object> details = new HashMap<>();
        details.put("rang", true);
        details.put("sound", volume);
        details.put("ambient", known(noise));
        details.put("lux", known(lux));
        DemoLink.send(context, "sound", "", details);
    }

    private void rise() {
        double progress = (SystemClock.elapsedRealtime() - rangAt) / (double) RING_MS;
        if (progress >= 1) {
            ringtone.stop();
            return;
        }
        setVolume(AlertPolicy.rising(firstVolume, progress));
        handler.postDelayed(rise, RISE_STEP_MS);
    }

    /** Someone reacted, so the sound is no longer needed. */
    void noticed() {
        if (!watching) {
            return;
        }
        stopWaiting();
        if (SystemClock.elapsedRealtime() - alertedAt > ANSWER_MS) {
            return;
        }
        count(rang ? AlertCounts.AFTER_SOUND : AlertCounts.BEFORE_SOUND);
        report(context.getString(rang ? R.string.noticed_sound : R.string.noticed));
        if (!rang) {
            DemoLink.send(context, "sound", "", Map.of("rang", false));
        }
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
        if (watching) {
            context.unregisterReceiver(reaction);
            watching = false;
        }
        if (handler.hasCallbacks(rise)) {
            handler.removeCallbacks(rise);
            ringtone.stop();
        }
        stopListening();
    }

    private void stopListening() {
        handler.removeCallbacks(listen);
        handler.removeCallbacks(ring);
        sensors.unregisterListener(this);
        if (ambient != null) {
            ambient.stop();
            ambient = null;
        }
    }

    private static Map<String, Object> levels(Alert alert, boolean inUse) {
        return Map.of("vibration", alert.vibration(), "sound", alert.sound() ? AlertPolicy.LOUDEST : 0,
                "visual", inUse ? "BANNER" : "NONE");
    }

    /** JSON has no NaN. */
    private static Double known(double value) {
        return Double.isNaN(value) ? null : value;
    }

    /**
     * Plays the sound and vibration set for the channel, which the phone would have played had NotificationCatcher
     * not muted it. Leaves any wait for another app running.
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

    private boolean play(Uri sound, double volume) {
        handler.removeCallbacks(rise);
        if (ringtone != null) {
            ringtone.stop(); // Alerts can follow each other closely.
        }
        ringtone = RingtoneManager.getRingtone(context, sound);
        if (ringtone == null) {
            Log.w("MANTA", "Notification sound unavailable");
            return false;
        }
        AudioManager audio = context.getSystemService(AudioManager.class);
        double ring = speakerDecibels(audio, AudioManager.STREAM_RING);
        double alarm = speakerDecibels(audio, AudioManager.STREAM_ALARM);
        // An app can only turn a sound down, so a low ring volume would hold the alert below the notification volume.
        ringtone.setAudioAttributes(alarm > ring
                ? new AudioAttributes.Builder(ALERT_AUDIO).setUsage(AudioAttributes.USAGE_ALARM).build() : ALERT_AUDIO);
        double gain = speakerDecibels(audio, AudioManager.STREAM_NOTIFICATION) - Math.max(ring, alarm);
        outputGain = Math.pow(10, gain / 20);
        setVolume(volume);
        ringtone.play();
        return true;
    }

    private void setVolume(double volume) {
        ringtone.setVolume((float) Math.min(1, volume * outputGain));
    }

    private static double speakerDecibels(AudioManager audio, int stream) {
        int index = audio.getStreamVolume(stream);
        return AlertPolicy.volumeDecibels(index,
                audio.getStreamVolumeDb(stream, index, AudioDeviceInfo.TYPE_BUILTIN_SPEAKER));
    }

    private String percent(double share) {
        return share == 0 ? context.getString(R.string.off) : Math.round(100 * share) + "%";
    }

    void close() {
        stopWaiting();
        if (ringtone != null) {
            ringtone.stop();
        }
        if (wakeLock.isHeld()) {
            wakeLock.release();
        }
    }
}
