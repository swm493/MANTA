package dev.manta.app;

import android.app.Notification;
import android.app.NotificationManager;
import android.content.Intent;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;
import android.util.Log;

import java.util.HashMap;
import java.util.Map;

/**
 * Replaces the sound and vibration of other apps' notifications. Apps left to MANTA get an alert that suits the
 * situation, and the rest get the one set on the phone.
 */
public final class NotificationCatcher extends NotificationListenerService {
    // The CNN and AmbientSound need one second of readings; the margin covers the start-up of both.
    private static final long SENSING_MS = 1_500;

    /** What MANTA stays silent for: ongoing status such as music or downloads. */
    private static final int NEVER_ALERTED = Notification.FLAG_ONGOING_EVENT
            | Notification.FLAG_FOREGROUND_SERVICE;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final BurstLimiter limiter = new BurstLimiter();
    /** When each notification now in the shade was last posted, by key. */
    private final Map<String, Long> shown = new HashMap<>();
    private AppSettings apps;
    private SituationAlert alert;
    private boolean sensing;
    /** Methods allowed for any of the apps that share the alert being prepared. */
    private int methodsInUse;

    @Override
    public void onListenerConnected() {
        // Silences the phone's own notification effects, but not calls. Ends when access is revoked.
        requestListenerHints(HINT_HOST_DISABLE_NOTIFICATION_EFFECTS);
        shown.clear();
        for (StatusBarNotification active : getActiveNotifications()) {
            shown.put(active.getKey(), active.getPostTime());
        }
        if (alert == null) {
            apps = new AppSettings(this);
            alert = new SituationAlert(this, handler);
        }
        Log.i("MANTA", "Listening to notifications");
    }

    @Override
    public void onListenerDisconnected() {
        stopService(new Intent(this, ListeningService.class));
    }

    @Override
    public void onNotificationPosted(StatusBarNotification posted, RankingMap rankings) {
        Long previous = shown.put(posted.getKey(), posted.getPostTime());
        if (previous != null && previous == posted.getPostTime()) {
            return; // After an app update, Android can register this listener twice and report each post twice.
        }
        boolean update = previous != null;
        Ranking ranking = new Ranking();
        if (alert == null || !rankings.getRanking(posted.getKey(), ranking) || !shouldAlert(posted, ranking, update)) {
            return;
        }
        Notification notification = posted.getNotification();
        int methods = apps.methods(posted.getPackageName());
        if (methods == AppSettings.PHONE_DEFAULT) {
            alert.playPhoneDefault(ranking.getChannel());
            report(posted.getPackageName(), getString(R.string.phone_default));
            demo("phone_default", posted.getPackageName(), Map.of());
            return;
        }
        if ((notification.flags & NEVER_ALERTED) != 0) {
            return;
        }
        String shortcut = notification.getShortcutId();
        // Messengers such as KakaoTalk give each chat room its own shortcut.
        String conversation = shortcut == null ? posted.getKey()
                : posted.getUser() + "|" + posted.getPackageName() + "|" + shortcut;
        if (!limiter.allow(conversation, SystemClock.elapsedRealtime())) {
            Log.i("MANTA", "Muted a burst from " + posted.getPackageName());
            AlertService.publish(getString(R.string.burst_muted, posted.getPackageName()));
            demo("burst", posted.getPackageName(), Map.of());
            return;
        }
        if (sensing) {
            methodsInUse |= methods;
            return; // Notifications that arrive while sensing share one alert.
        }
        sensing = true;
        methodsInUse = methods;
        if (alert.needsSensing()) {
            alert.start(SENSING_MS);
            demo("sensing", posted.getPackageName(), Map.of("sensingMs", SENSING_MS));
            handler.postDelayed(() -> deliver(posted.getPackageName()), SENSING_MS);
        } else {
            deliver(posted.getPackageName());
        }
    }

    private void deliver(String source) {
        SituationAlert.Result result = alert.deliver(methodsInUse);
        if (result == null) {
            handler.postDelayed(() -> deliver(source), SituationAlert.RETRY_MS);
            return;
        }
        sensing = false;
        report(source, result.summary());
        demo("decided", source, result.decision());
    }

    private void demo(String kind, String source, Map<String, Object> details) {
        DemoLink.send(this, kind, DemoLink.appName(this, source), details);
    }

    private boolean shouldAlert(StatusBarNotification posted, Ranking ranking, boolean update) {
        Notification notification = posted.getNotification();
        if (posted.getPackageName().equals(getPackageName())
                || update && (notification.flags & Notification.FLAG_ONLY_ALERT_ONCE) != 0
                || Notification.CATEGORY_CALL.equals(notification.category)
                || !groupAllowsAlert(notification.getGroup(), notification.flags, notification.getGroupAlertBehavior())
                || !ranking.matchesInterruptionFilter()) {
            return false;
        }
        // Quiet posts stay quiet. KakaoTalk uses a LOW channel for messages that show no banner.
        return ranking.getImportance() >= NotificationManager.IMPORTANCE_DEFAULT;
    }

    /**
     * In a group, the phone alerts for either the summary or the other notifications if the app asks it to.
     * NotificationCompat.setSilent relies on this: it leaves the alert to a summary that never comes.
     */
    static boolean groupAllowsAlert(String group, int flags, int groupAlertBehavior) {
        boolean summary = (flags & Notification.FLAG_GROUP_SUMMARY) != 0;
        boolean summaryAlerts = groupAlertBehavior == Notification.GROUP_ALERT_SUMMARY;
        return group == null || summary == summaryAlerts;
    }

    private void report(String source, String summary) {
        Log.i("MANTA", "Alerted for " + source + ": " + summary.replace('\n', ' '));
        AlertService.publish(getString(R.string.real_alert, source, summary));
    }

    @Override
    public void onNotificationRemoved(StatusBarNotification removed) {
        shown.remove(removed.getKey());
    }

    @Override
    public void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        if (alert != null) {
            alert.close();
        }
        super.onDestroy();
    }
}
