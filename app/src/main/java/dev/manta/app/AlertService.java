package dev.manta.app;

import android.Manifest;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.ContentUris;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.pm.ServiceInfo;
import android.database.Cursor;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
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
import android.provider.CalendarContract.Attendees;
import android.provider.CalendarContract.Events;
import android.provider.CalendarContract.Instances;
import android.provider.Settings;
import android.util.Log;

import dev.manta.app.AlertPolicy.Alert;
import dev.manta.app.AlertPolicy.Mode;
import dev.manta.app.AlertPolicy.Situation;
import dev.manta.app.AlertPolicy.Visual;

/** Senses the phone's situation for a few seconds, then delivers one test alert that suits it. */
public final class AlertService extends Service implements SensorEventListener {
    static final String IMPORTANT = "important";
    static final String SETTINGS = "settings";
    static final String MODE = "mode";
    static final String FALLBACK = "fallback";
    static final String CALENDAR = "calendar";
    private static final String SENSING_CHANNEL = "sensing";
    private static final String BANNER_CHANNEL = "banner";
    private static final String QUIET_CHANNEL = "quiet";
    private static final int SENSING_NOTIFICATION = 1;
    private static final int ALERT_NOTIFICATION = 2;
    private static final int SAMPLE_PERIOD_US = 20_000;
    private static final long DELAY_MS = 10_000;
    // Keeps the process in the foreground until the vibration and sound finish.
    private static final long OUTPUT_MS = 4_000;
    private static final AudioAttributes NOTIFICATION_AUDIO = new AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_NOTIFICATION)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build();

    static boolean running;
    static String status;
    static Runnable statusListener;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final SituationEstimator estimator = new SituationEstimator();
    private NotificationManager notifications;
    private SensorManager sensors;
    private PowerManager power;
    private PowerManager.WakeLock wakeLock;
    private Ringtone ringtone;

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (running) {
            return START_NOT_STICKY;
        }
        running = true;
        try {
            notifications = getSystemService(NotificationManager.class);
            createChannels();
            startForeground(SENSING_NOTIFICATION, sensingNotification(), Build.VERSION.SDK_INT >= 34
                    ? ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE : 0);
            notifications.cancel(ALERT_NOTIFICATION);

            power = getSystemService(PowerManager.class);
            wakeLock = power.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "MANTA:Alert");
            wakeLock.acquire(DELAY_MS + OUTPUT_MS + 5_000);
            sensors = getSystemService(SensorManager.class);
            register(Sensor.TYPE_LINEAR_ACCELERATION);
            register(Sensor.TYPE_GYROSCOPE);
            register(Sensor.TYPE_LIGHT);

            publish(getString(R.string.sensing));
            boolean important = intent.getBooleanExtra(IMPORTANT, false);
            handler.postDelayed(() -> deliver(important), DELAY_MS);
        } catch (RuntimeException failure) {
            Log.e("MANTA", "Unable to prepare the alert", failure);
            publish(getString(R.string.start_error));
            stopSelf();
        }
        return START_NOT_STICKY;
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

    private void deliver(boolean important) {
        sensors.unregisterListener(this);
        SharedPreferences settings = getSharedPreferences(SETTINGS, MODE_PRIVATE);
        Mode mode = Mode.valueOf(settings.getString(MODE, Mode.AUTO.name()));
        Mode fallback = Mode.valueOf(settings.getString(FALLBACK, Mode.VIBRATE.name()));
        Situation situation = estimator.estimate(SystemClock.elapsedRealtimeNanos(), power.isInteractive());
        boolean meeting = settings.getBoolean(CALENDAR, false) && inMeeting();
        int ringer = getSystemService(AudioManager.class).getRingerMode();
        Alert chosen = AlertPolicy.choose(mode, fallback, situation, meeting, important);
        // Every restricting filter has a higher value than ALL; UNKNOWN is lower.
        Alert alert = chosen.limitedBy(
                notifications.getCurrentInterruptionFilter() > NotificationManager.INTERRUPTION_FILTER_ALL,
                ringer == AudioManager.RINGER_MODE_SILENT,
                ringer == AudioManager.RINGER_MODE_VIBRATE);

        String situationName = label(R.array.situations, situation.ordinal());
        if (meeting) {
            situationName = getString(R.string.during_meeting, situationName);
        }
        show(alert.visual(), important, situationName);
        vibrate(alert.vibration());
        play(alert.sound());
        String result = getString(R.string.result, situationName, label(R.array.modes, mode.ordinal()),
                label(R.array.vibration_levels, alert.vibration()), label(R.array.sound_levels, alert.sound()),
                label(R.array.visuals, alert.visual().ordinal()), estimator.readings());
        publish(alert.equals(chosen) ? result : result + "\n" + getString(R.string.limited));
        handler.postDelayed(this::stopSelf, OUTPUT_MS);
    }

    /** Treats any timed event the user is busy for and has not declined as a meeting. */
    private boolean inMeeting() {
        if (checkSelfPermission(Manifest.permission.READ_CALENDAR) != PackageManager.PERMISSION_GRANTED) {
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
        try (Cursor events = getContentResolver().query(
                uri.build(), new String[]{Instances.EVENT_ID}, busy, null, null)) {
            return events != null && events.getCount() > 0;
        } catch (RuntimeException failure) {
            Log.w("MANTA", "Calendar lookup failed", failure);
            return false;
        }
    }

    private void show(Visual visual, boolean important, String situation) {
        // Even without a visual cue, the message stays in the notification shade.
        String channel = visual == Visual.NONE ? QUIET_CHANNEL : BANNER_CHANNEL;
        notifications.notify(ALERT_NOTIFICATION, new Notification.Builder(this, channel)
                .setSmallIcon(android.R.drawable.ic_popup_reminder)
                .setContentTitle(getString(important ? R.string.alert_important : R.string.alert_normal))
                .setContentText(getString(R.string.alert_text, situation))
                .setContentIntent(openApp())
                .setAutoCancel(true)
                .build());
        if (visual == Visual.WAKE_SCREEN) {
            wakeScreen();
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
            case 3 -> VibrationEffect.createWaveform(
                    new long[]{400, 200, 400, 200, 400}, new int[]{255, 0, 255, 0, 255}, -1);
            default -> null;
        };
        if (effect != null) {
            getSystemService(Vibrator.class).vibrate(effect, NOTIFICATION_AUDIO);
        }
    }

    private void play(int level) {
        if (level == 0) {
            return;
        }
        ringtone = RingtoneManager.getRingtone(this, Settings.System.DEFAULT_NOTIFICATION_URI);
        if (ringtone == null) {
            Log.w("MANTA", "No default notification sound");
            return;
        }
        ringtone.setAudioAttributes(NOTIFICATION_AUDIO);
        ringtone.setVolume(level == 1 ? 0.3f : 0.7f);
        ringtone.play();
    }

    private void createChannels() {
        // Channel sound and vibration are fixed once created, so the service plays them itself.
        createChannel(SENSING_CHANNEL, R.string.channel_sensing, NotificationManager.IMPORTANCE_LOW);
        createChannel(BANNER_CHANNEL, R.string.channel_banner, NotificationManager.IMPORTANCE_HIGH);
        createChannel(QUIET_CHANNEL, R.string.channel_quiet, NotificationManager.IMPORTANCE_LOW);
    }

    private void createChannel(String id, int name, int importance) {
        NotificationChannel channel = new NotificationChannel(id, getString(name), importance);
        channel.setSound(null, null);
        channel.enableVibration(false);
        notifications.createNotificationChannel(channel);
    }

    private Notification sensingNotification() {
        Notification.Builder sensing = new Notification.Builder(this, SENSING_CHANNEL)
                .setSmallIcon(android.R.drawable.ic_menu_compass)
                .setContentTitle(getString(R.string.app_name))
                .setContentText(getString(R.string.channel_sensing))
                .setContentIntent(openApp())
                .setOngoing(true);
        if (Build.VERSION.SDK_INT >= 31) {
            // The default delay would show this just as the alert arrives.
            sensing.setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE);
        }
        return sensing.build();
    }

    private PendingIntent openApp() {
        return PendingIntent.getActivity(this, 0,
                new Intent(this, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
                PendingIntent.FLAG_IMMUTABLE);
    }

    private String label(int array, int index) {
        return getResources().getStringArray(array)[index];
    }

    private static void publish(String message) {
        status = message;
        if (statusListener != null) {
            statusListener.run();
        }
    }

    @Override
    public void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        if (sensors != null) {
            sensors.unregisterListener(this);
        }
        if (ringtone != null) {
            ringtone.stop();
        }
        if (wakeLock != null && wakeLock.isHeld()) {
            wakeLock.release();
        }
        running = false;
        publish(status);
        super.onDestroy();
    }
}
