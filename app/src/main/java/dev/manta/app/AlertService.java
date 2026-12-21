package dev.manta.app;

import android.Manifest;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.util.Log;

import java.util.Map;

import dev.manta.app.AlertPolicy.Visual;

/** Senses the phone's situation for a few seconds, then delivers one test alert that suits it. */
public final class AlertService extends Service {
    static final String SETTINGS = "settings";
    static final String CALENDAR = "calendar";
    private static final String SENSING_CHANNEL = "sensing";
    private static final String BANNER_CHANNEL = "banner";
    private static final String QUIET_CHANNEL = "quiet";
    private static final int SENSING_NOTIFICATION = 1;
    private static final int ALERT_NOTIFICATION = 2;
    private static final long DELAY_MS = 10_000;

    static boolean running;
    static String status;
    static Runnable statusListener;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private NotificationManager notifications;
    private SituationAlert alert;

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
            int type = Build.VERSION.SDK_INT >= 34 ? ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE : 0;
            if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                type |= ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE;
            }
            startForeground(SENSING_NOTIFICATION, sensingNotification(), type);
            notifications.cancel(ALERT_NOTIFICATION);

            alert = new SituationAlert(this, handler);
            alert.start(DELAY_MS);

            publish(getString(R.string.sensing));
            DemoLink.send(this, "sensing", getString(R.string.alert_title), Map.of("sensingMs", DELAY_MS));
            handler.postDelayed(this::deliver, DELAY_MS);
        } catch (RuntimeException failure) {
            Log.e("MANTA", "Unable to prepare the alert", failure);
            publish(getString(R.string.start_error));
            stopSelf();
        }
        return START_NOT_STICKY;
    }

    private void deliver() {
        SituationAlert.Result result = alert.deliver(AlertPolicy.ALL_METHODS);
        if (result == null) {
            handler.postDelayed(this::deliver, SituationAlert.RETRY_MS);
            return;
        }
        show(result.alert().visual(), result.situation());
        publish(result.summary());
        DemoLink.send(this, "decided", getString(R.string.alert_title), result.decision());
        handler.postDelayed(this::stopSelf, SituationAlert.OUTPUT_MS);
    }

    private void show(Visual visual, String situation) {
        // Even without a visual cue, the message stays in the notification shade.
        String channel = visual == Visual.NONE ? QUIET_CHANNEL : BANNER_CHANNEL;
        notifications.notify(ALERT_NOTIFICATION, new Notification.Builder(this, channel)
                .setSmallIcon(android.R.drawable.ic_popup_reminder)
                .setContentTitle(getString(R.string.alert_title))
                .setContentText(getString(R.string.alert_text, situation))
                .setContentIntent(openApp())
                .setAutoCancel(true)
                .build());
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

    static void publish(String message) {
        status = message;
        if (statusListener != null) {
            statusListener.run();
        }
    }

    @Override
    public void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        if (alert != null) {
            alert.close();
        }
        running = false;
        publish(status);
        super.onDestroy();
    }
}
