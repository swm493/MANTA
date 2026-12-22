package dev.manta.app;

import android.content.Context;
import android.content.SharedPreferences;

/** How many real alerts were answered before or after the sound. The rest had no reaction in time. */
final class AlertCounts {
    static final String ALERTS = "alerts";
    static final String BEFORE_SOUND = "beforeSound";
    static final String AFTER_SOUND = "afterSound";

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
        int after = counts.getInt(AFTER_SOUND, 0);
        return context.getString(R.string.counts, alerts, before, after, alerts - before - after);
    }

    private static SharedPreferences saved(Context context) {
        return context.getSharedPreferences("counts", Context.MODE_PRIVATE);
    }
}
