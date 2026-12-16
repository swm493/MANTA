package dev.manta.app;

import android.content.Context;
import android.content.SharedPreferences;

/** Which apps are left to MANTA, and which alert methods it may use for each. */
final class AppSettings {
    /** The app is not left to MANTA and alerts the way the phone is set up. */
    static final int PHONE_DEFAULT = -1;

    private final SharedPreferences saved;

    AppSettings(Context context) {
        saved = context.getSharedPreferences("apps", Context.MODE_PRIVATE);
    }

    /** The AlertPolicy methods MANTA may use, or PHONE_DEFAULT. Apps start left to MANTA with every method. */
    int methods(String packageName) {
        return saved.getInt(packageName, AlertPolicy.ALL_METHODS);
    }

    void save(String packageName, int methods) {
        saved.edit().putInt(packageName, methods).apply();
    }
}
