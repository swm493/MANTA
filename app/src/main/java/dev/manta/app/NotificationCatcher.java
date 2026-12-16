package dev.manta.app;

import android.app.Notification;
import android.app.NotificationManager;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;
import android.util.Log;

import java.util.HashMap;
import java.util.Map;

/** Replaces the sound and vibration of other apps' notifications with an alert that suits the situation. */
public final class NotificationCatcher extends NotificationListenerService {
    // SituationEstimator needs its whole window; the margin covers sensor start-up.
    private static final long SENSING_MS = SituationEstimator.WINDOW_NS / 1_000_000 + 300;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final BurstLimiter limiter = new BurstLimiter();
    /** When each notification now in the shade was last posted, by key. */
    private final Map<String, Long> shown = new HashMap<>();
    private SituationAlert alert;
    private boolean sensing;

    @Override
    public void onListenerConnected() {
        // Silences the phone's own notification effects, but not calls. Ends when access is revoked.
        requestListenerHints(HINT_HOST_DISABLE_NOTIFICATION_EFFECTS);
        shown.clear();
        for (StatusBarNotification active : getActiveNotifications()) {
            shown.put(active.getKey(), active.getPostTime());
        }
        if (alert == null) {
            alert = new SituationAlert(this, handler);
        }
        Log.i("MANTA", "Listening to notifications");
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
        String shortcut = notification.getShortcutId();
        // Messengers such as KakaoTalk give each chat room its own shortcut.
        String conversation = shortcut == null ? posted.getKey()
                : posted.getUser() + "|" + posted.getPackageName() + "|" + shortcut;
        if (!limiter.allow(conversation, SystemClock.elapsedRealtime())) {
            Log.i("MANTA", "Muted a burst from " + posted.getPackageName());
            AlertService.publish(getString(R.string.burst_muted, posted.getPackageName()));
            return;
        }
        if (sensing) {
            return; // Notifications that arrive while sensing share one alert.
        }
        sensing = true;
        alert.start(SENSING_MS);
        handler.postDelayed(() -> deliver(posted.getPackageName()), SENSING_MS);
    }

    private boolean shouldAlert(StatusBarNotification posted, Ranking ranking, boolean update) {
        Notification notification = posted.getNotification();
        int skipped = Notification.FLAG_GROUP_SUMMARY | Notification.FLAG_ONGOING_EVENT
                | Notification.FLAG_FOREGROUND_SERVICE;
        if (posted.getPackageName().equals(getPackageName())
                || (notification.flags & skipped) != 0
                || update && (notification.flags & Notification.FLAG_ONLY_ALERT_ONCE) != 0
                || Notification.CATEGORY_CALL.equals(notification.category)
                || !ranking.matchesInterruptionFilter()) {
            return false;
        }
        // KakaoTalk posts messages on a silent channel when its own sound is off, so messages count from LOW.
        return ranking.getImportance() >= (Notification.CATEGORY_MESSAGE.equals(notification.category)
                ? NotificationManager.IMPORTANCE_LOW : NotificationManager.IMPORTANCE_DEFAULT);
    }

    private void deliver(String source) {
        SituationAlert.Result result = alert.deliver();
        sensing = false;
        Log.i("MANTA", "Alerted for " + source + ": " + result.summary().replace('\n', ' '));
        AlertService.publish(getString(R.string.real_alert, source, result.summary()));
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
