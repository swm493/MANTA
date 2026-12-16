package dev.manta.app;

import android.Manifest;
import android.app.Activity;
import android.app.NotificationManager;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.view.WindowInsets;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;

import java.util.Arrays;

import dev.manta.app.AlertPolicy.Mode;

public final class MainActivity extends Activity {
    private static final int SEND_NORMAL = 1;
    private static final int SEND_IMPORTANT = 2;
    private static final int USE_CALENDAR = 3;
    private SharedPreferences settings;
    private CheckBox calendar;
    private Button sendNormal;
    private Button sendImportant;
    private TextView status;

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

        Mode[] modes = Mode.values();
        addChoice(content, R.id.mode, R.string.mode, AlertService.MODE, modes, Mode.AUTO);
        addChoice(content, R.id.fallback, R.string.fallback, AlertService.FALLBACK,
                Arrays.copyOfRange(modes, 1, modes.length), Mode.VIBRATE);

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

        sendNormal = addButton(content, R.string.send_normal, SEND_NORMAL);
        sendImportant = addButton(content, R.string.send_important, SEND_IMPORTANT);
        status = addText(content, "");
        status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        refreshStatus();
    }

    @Override
    protected void onStart() {
        super.onStart();
        AlertService.statusListener = this::refreshStatus;
        if (AlertService.status != null) {
            refreshStatus();
        }
    }

    @Override
    protected void onStop() {
        AlertService.statusListener = null;
        super.onStop();
    }

    private void addChoice(LinearLayout content, int id, int label, String key, Mode[] modes, Mode initial) {
        addText(content, getString(label)).setLabelFor(id);
        String[] names = getResources().getStringArray(R.array.modes);
        ArrayAdapter<String> adapter = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item,
                Arrays.stream(modes).map(mode -> names[mode.ordinal()]).toArray(String[]::new));
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        Spinner spinner = new Spinner(this);
        spinner.setId(id);
        spinner.setMinimumHeight(Math.round(48 * getResources().getDisplayMetrics().density));
        spinner.setAdapter(adapter);
        Mode saved = Mode.valueOf(settings.getString(key, initial.name()));
        spinner.setSelection(Arrays.asList(modes).indexOf(saved));
        spinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long itemId) {
                settings.edit().putString(key, modes[position].name()).apply();
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {
            }
        });
        content.addView(spinner);
    }

    private Button addButton(LinearLayout content, int label, int request) {
        Button button = new Button(this);
        button.setText(label);
        button.setOnClickListener(view -> {
            if (Build.VERSION.SDK_INT >= 33 && !granted(Manifest.permission.POST_NOTIFICATIONS)) {
                requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, request);
            } else if (!getSystemService(NotificationManager.class).areNotificationsEnabled()) {
                status.setText(R.string.notification_permission_required);
            } else {
                send(request);
            }
        });
        content.addView(button);
        return button;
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
        } else if (allowed) {
            send(request);
        } else {
            status.setText(R.string.notification_permission_required);
        }
    }

    private void send(int request) {
        try {
            startForegroundService(new Intent(this, AlertService.class)
                    .putExtra(AlertService.IMPORTANT, request == SEND_IMPORTANT));
            sendNormal.setEnabled(false);
            sendImportant.setEnabled(false);
        } catch (IllegalStateException | SecurityException error) {
            status.setText(R.string.start_error);
        }
    }

    private void refreshStatus() {
        sendNormal.setEnabled(!AlertService.running);
        sendImportant.setEnabled(!AlertService.running);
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
