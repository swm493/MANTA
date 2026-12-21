package dev.manta.app;

import android.app.Notification;

import org.junit.Test;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public final class NotificationCatcherTest {
    private static final int SUMMARY = Notification.FLAG_GROUP_SUMMARY;

    @Test
    public void onlyOneSideOfAGroupAlerts() {
        assertTrue(NotificationCatcher.groupAllowsAlert(null, 0, Notification.GROUP_ALERT_ALL));
        assertTrue(NotificationCatcher.groupAllowsAlert("chat", 0, Notification.GROUP_ALERT_ALL));
        assertFalse(NotificationCatcher.groupAllowsAlert("chat", SUMMARY, Notification.GROUP_ALERT_ALL));
        assertTrue(NotificationCatcher.groupAllowsAlert("chat", SUMMARY, Notification.GROUP_ALERT_SUMMARY));
    }

    @Test
    public void silentPostsStaySilent() {
        // What NotificationCompat.setSilent(true) produces.
        assertFalse(NotificationCatcher.groupAllowsAlert("silent", 0, Notification.GROUP_ALERT_SUMMARY));
        assertFalse(NotificationCatcher.groupAllowsAlert("silent", SUMMARY, Notification.GROUP_ALERT_CHILDREN));
    }
}
