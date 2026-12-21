package dev.manta.app;

import android.content.Context;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import org.json.JSONObject;

import java.io.IOException;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Shows each decision on a laptop running demo/manta_demo_server.cjs. Alerts never wait for it, and nothing is sent
 * unless the user has entered an address. Notification text is never sent.
 */
final class DemoLink {
    static final String ADDRESS = "demo_address";
    private static final int TIMEOUT_MS = 3_000;
    // One thread keeps the events in order.
    private static final ExecutorService SENDER = Executors.newSingleThreadExecutor();

    private DemoLink() {
    }

    static String address(Context context) {
        return context.getSharedPreferences(AlertService.SETTINGS, Context.MODE_PRIVATE).getString(ADDRESS, "");
    }

    static void send(Context context, String kind, String source, Map<String, Object> details) {
        String address = address(context);
        if (address.isEmpty()) {
            return;
        }
        String body = body(kind, source, details);
        SENDER.execute(() -> {
            try {
                post(address, body);
            } catch (IOException | RuntimeException failure) {
                Log.w("MANTA", "Demo laptop unreachable", failure);
            }
        });
    }

    /** Greets the laptop and shows on the phone whether it answered. */
    static void check(Context context) {
        String address = address(context);
        if (address.isEmpty()) {
            AlertService.publish(context.getString(R.string.demo_off));
            return;
        }
        AlertService.publish(context.getString(R.string.demo_checking));
        String body = body("hello", Build.MODEL, Map.of());
        SENDER.execute(() -> {
            int message = R.string.demo_connected;
            try {
                post(address, body);
            } catch (IOException | RuntimeException failure) {
                Log.w("MANTA", "Demo laptop unreachable", failure);
                message = R.string.demo_failed;
            }
            String result = context.getString(message, address);
            new Handler(Looper.getMainLooper()).post(() -> AlertService.publish(result));
        });
    }

    static String appName(Context context, String packageName) {
        PackageManager packages = context.getPackageManager();
        try {
            return packages.getApplicationLabel(packages.getApplicationInfo(packageName, 0)).toString();
        } catch (PackageManager.NameNotFoundException hidden) {
            return packageName;
        }
    }

    private static String body(String kind, String source, Map<String, Object> details) {
        Map<String, Object> event = new HashMap<>(details);
        event.put("kind", kind);
        event.put("source", source);
        return new JSONObject(event).toString();
    }

    private static void post(String address, String body) throws IOException {
        HttpURLConnection connection = (HttpURLConnection) new URL("http://" + address + "/api/event").openConnection();
        try {
            connection.setConnectTimeout(TIMEOUT_MS);
            connection.setReadTimeout(TIMEOUT_MS);
            connection.setRequestProperty("Content-Type", "application/json");
            connection.setDoOutput(true);
            connection.getOutputStream().write(body.getBytes(StandardCharsets.UTF_8));
            int code = connection.getResponseCode();
            if (code != HttpURLConnection.HTTP_NO_CONTENT) {
                throw new IOException("HTTP " + code);
            }
        } finally {
            connection.disconnect();
        }
    }
}
