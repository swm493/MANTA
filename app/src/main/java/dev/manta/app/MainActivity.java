package dev.manta.app;

import android.Manifest;
import android.app.Activity;
import android.app.NotificationManager;
import android.content.ComponentName;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.text.InputType;
import android.view.View;
import android.view.WindowInsets;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

public final class MainActivity extends Activity {
    private static final int SEND = 1;
    private static final int USE_CALENDAR = 2;
    private static final int USE_MICROPHONE = 3;
    private SharedPreferences settings;
    private CheckBox calendar;
    private Button microphone;
    private Button send;
    private TextView access;
    private TextView status;
    private TextView counts;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        settings = getSharedPreferences(AlertService.SETTINGS, MODE_PRIVATE);
        ScrollView scroll = new ScrollView(this);
        scroll.setOnApplyWindowInsetsListener((view, insets) -> {
            var bars = insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
            view.setPadding(bars.left, bars.top, bars.right, bars.bottom);
            return insets;
        });
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        int padding = Math.round(20 * getResources().getDisplayMetrics().density);
        content.setPadding(padding, padding, padding, padding);
        scroll.addView(content);
        setContentView(scroll);

        TextView title = addText(content, getString(R.string.app_name));
        title.setTextSize(24);
        title.setAccessibilityHeading(true);
        addText(content, getString(R.string.instructions));

        Button apps = new Button(this);
        apps.setText(R.string.open_apps);
        apps.setOnClickListener(view -> startActivity(new Intent(this, AppsActivity.class)));
        content.addView(apps);

        calendar = new CheckBox(this);
        calendar.setText(R.string.calendar);
        calendar.setChecked(settings.getBoolean(AlertService.CALENDAR, false)
                && granted(Manifest.permission.READ_CALENDAR));
        calendar.setOnCheckedChangeListener((view, checked) -> {
            settings.edit().putBoolean(AlertService.CALENDAR, checked).apply();
            if (checked && !granted(Manifest.permission.READ_CALENDAR)) {
                requestPermissions(new String[]{Manifest.permission.READ_CALENDAR}, USE_CALENDAR);
            }
        });
        content.addView(calendar);

        microphone = new Button(this);
        microphone.setText(R.string.microphone);
        microphone.setVisibility(granted(Manifest.permission.RECORD_AUDIO) ? View.GONE : View.VISIBLE);
        microphone.setOnClickListener(view ->
                requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, USE_MICROPHONE));
        content.addView(microphone);

        access = addText(content, "");
        Button openAccess = new Button(this);
        openAccess.setText(R.string.open_access);
        openAccess.setOnClickListener(view ->
                startActivity(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)));
        content.addView(openAccess);

        TextView demoLabel = addText(content, getString(R.string.demo_address));
        EditText demoAddress = new EditText(this);
        demoAddress.setId(View.generateViewId());
        demoLabel.setLabelFor(demoAddress.getId());
        demoAddress.setHint(R.string.demo_hint);
        demoAddress.setSingleLine();
        demoAddress.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        demoAddress.setText(DemoLink.address(this));
        content.addView(demoAddress);
        Button demoCheck = new Button(this);
        demoCheck.setText(R.string.demo_check);
        demoCheck.setOnClickListener(view -> {
            settings.edit().putString(DemoLink.ADDRESS, demoAddress.getText().toString().trim()).apply();
            DemoLink.check(getApplicationContext());
        });
        content.addView(demoCheck);

        send = new Button(this);
        send.setText(R.string.send);
        send.setOnClickListener(view -> {
            if (Build.VERSION.SDK_INT >= 33 && !granted(Manifest.permission.POST_NOTIFICATIONS)) {
                requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, SEND);
            } else if (!getSystemService(NotificationManager.class).areNotificationsEnabled()) {
                status.setText(R.string.notification_permission_required);
            } else {
                send();
            }
        });
        content.addView(send);
        counts = addText(content, "");
        status = addText(content, "");
        status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        refreshStatus();
    }

    @Override
    protected void onStart() {
        super.onStart();
        access.setText(catching() ? R.string.access_on : R.string.access_off);
        AlertService.statusListener = this::refreshStatus;
        refreshStatus();
    }

    @Override
    protected void onResume() {
        super.onResume();
        keepMicrophone();
    }

    /** Only an open app may start this, so it also restarts here after a reboot or an update. */
    private void keepMicrophone() {
        Intent service = new Intent(this, ListeningService.class);
        if (catching() && granted(Manifest.permission.RECORD_AUDIO)) {
            startForegroundService(service);
        } else {
            stopService(service);
        }
    }

    private boolean catching() {
        return getSystemService(NotificationManager.class).isNotificationListenerAccessGranted(
                new ComponentName(this, NotificationCatcher.class));
    }

    @Override
    protected void onStop() {
        AlertService.statusListener = null;
        super.onStop();
    }

    @Override
    public void onRequestPermissionsResult(int request, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(request, permissions, results);
        if (results.length == 0) {
            return; // The request was interrupted, not answered.
        }
        boolean allowed = results[0] == PackageManager.PERMISSION_GRANTED;
        if (request == USE_CALENDAR) {
            if (!allowed) {
                calendar.setChecked(false);
                status.setText(R.string.calendar_permission_required);
            }
        } else if (request == USE_MICROPHONE) {
            if (allowed) {
                microphone.setVisibility(View.GONE);
            } else {
                status.setText(R.string.microphone_permission_required);
            }
        } else if (allowed) {
            send();
        } else {
            status.setText(R.string.notification_permission_required);
        }
    }

    private void send() {
        try {
            startForegroundService(new Intent(this, AlertService.class));
            send.setEnabled(false);
        } catch (IllegalStateException | SecurityException error) {
            status.setText(R.string.start_error);
        }
    }

    private void refreshStatus() {
        send.setEnabled(!AlertService.running);
        counts.setText(AlertCounts.text(this));
        status.setText(AlertService.status == null ? getString(R.string.ready) : AlertService.status);
    }

    private boolean granted(String permission) {
        return checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED;
    }

    private TextView addText(LinearLayout content, String text) {
        TextView view = new TextView(this);
        view.setText(text);
        view.setTextSize(16);
        content.addView(view);
        return view;
    }
}
