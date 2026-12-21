package dev.manta.app;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.IBinder;
import android.util.Log;

/**
 * Lets NotificationCatcher use the microphone while the screen is off. Android allows that only while a service like
 * this one, started with the app open, shows a notification. It records nothing itself; AmbientSound does, briefly.
 */
public final class ListeningService extends Service {
    private static final String CHANNEL = "listening";
    private static final int NOTIFICATION = 3;

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        NotificationChannel channel = new NotificationChannel(
                CHANNEL, getString(R.string.channel_listening), NotificationManager.IMPORTANCE_LOW);
        getSystemService(NotificationManager.class).createNotificationChannel(channel);
        Notification notification = new Notification.Builder(this, CHANNEL)
                .setSmallIcon(android.R.drawable.ic_menu_compass)
                .setContentTitle(getString(R.string.listening_title))
                .setContentText(getString(R.string.listening_text))
                .setContentIntent(PendingIntent.getActivity(this, 0,
                        new Intent(this, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
                        PendingIntent.FLAG_IMMUTABLE))
                .setOngoing(true)
                .build();
        try {
            startForeground(NOTIFICATION, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE);
        } catch (RuntimeException refused) {
            Log.w("MANTA", "Unable to keep the microphone available", refused);
            stopSelf();
        }
        // Android would refuse the microphone to a restart in the background, so opening the app starts it again.
        return START_NOT_STICKY;
    }
}
