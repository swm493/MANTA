package dev.manta.app;

import android.content.Context;
import android.content.SharedPreferences;

/** How many real alerts were answered before the sound. The rest rang. */
final class AlertCounts {
    static final String ALERTS = "alerts";
    static final String BEFORE_SOUND = "beforeSound";

    private AlertCounts() {
    }

    static void add(Context context, String outcome) {
        SharedPreferences counts = saved(context);
        counts.edit().putInt(outcome, counts.getInt(outcome, 0) + 1).apply();
    }

    static String text(Context context) {
        SharedPreferences counts = saved(context);
        int alerts = counts.getInt(ALERTS, 0);
        int before = counts.getInt(BEFORE_SOUND, 0);
        return context.getString(R.string.counts, alerts, before, alerts - before);
    }

    private static SharedPreferences saved(Context context) {
        return context.getSharedPreferences("counts", Context.MODE_PRIVATE);
    }
}
