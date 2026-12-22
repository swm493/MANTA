package dev.manta.collector;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.hardware.Sensor;
import android.hardware.SensorManager;
import android.media.AudioManager;
import android.os.Build;
import android.os.Bundle;
import android.text.InputFilter;
import android.text.InputType;
import android.view.View;
import android.view.WindowInsets;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;

public final class MainActivity extends Activity {
    private static final int SENSOR_PERMISSIONS = 1;
    private static final String HEART_RATE_PERMISSION = "android.permission.health.READ_HEART_RATE";
    /** How many entries of the situations array each outcome button shows, in order. */
    private static final int[] SITUATIONS_PER_OUTCOME = {4, 3, 7};
    private RadioGroup outcomes;
    private RadioGroup situations;
    private RadioGroup people;
    private EditText name;
    private CheckBox ultrasound;
    private CheckBox vibration;
    private CheckBox reacting;
    private CheckBox ignoring;
    private Button start;
    private Button stop;
    private TextView status;

    private final Runnable statusListener = this::refreshStatus;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        ScrollView scroll = new ScrollView(this);
        scroll.setOnApplyWindowInsetsListener((view, insets) -> {
            var bars = insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
            int keyboard = insets.getInsets(WindowInsets.Type.ime()).bottom;
            view.setPadding(bars.left, bars.top, bars.right, Math.max(bars.bottom, keyboard));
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
        addText(content, getString(R.string.microphone_info));

        SensorManager sensors = getSystemService(SensorManager.class);
        addText(content, getString(R.string.sensors, sensors.getSensorList(Sensor.TYPE_ALL).size()));

        addText(content, getString(R.string.choose_situation));
        outcomes = addChoices(content, LinearLayout.HORIZONTAL);
        situations = addChoices(content, LinearLayout.VERTICAL);
        addText(content, getString(R.string.choose_person));
        people = addChoices(content, LinearLayout.HORIZONTAL);
        for (String outcome : getResources().getStringArray(R.array.outcomes)) {
            addChoice(outcomes, outcome, outcome);
        }
        for (String person : getResources().getStringArray(R.array.people)) {
            addChoice(people, person, person);
        }
        outcomes.setOnCheckedChangeListener((group, id) -> showSituations());
        situations.setOnCheckedChangeListener((group, id) -> fillName());
        people.setOnCheckedChangeListener((group, id) -> fillName());

        TextView nameLabel = addText(content, getString(R.string.measurement_name));
        nameLabel.setLabelFor(R.id.measurement_name);
        name = new EditText(this);
        name.setId(R.id.measurement_name);
        name.setHint(R.string.measurement_example);
        name.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        name.setSingleLine(true);
        name.setFilters(new InputFilter[]{new InputFilter.LengthFilter(80)});
        content.addView(name);
        outcomes.check(outcomes.getChildAt(0).getId());
        ultrasound = new CheckBox(this);
        ultrasound.setText(R.string.ultrasound);
        content.addView(ultrasound);
        vibration = new CheckBox(this);
        vibration.setText(R.string.vibration);
        content.addView(vibration);
        reacting = new CheckBox(this);
        reacting.setText(R.string.reacting);
        content.addView(reacting);
        ignoring = new CheckBox(this);
        ignoring.setText(R.string.ignoring);
        content.addView(ignoring);
        excludeOthers(vibration, reacting, ignoring);

        start = new Button(this);
        start.setText(R.string.start);
        start.setOnClickListener(view -> startRecording());
        content.addView(start);
        stop = new Button(this);
        stop.setText(R.string.stop);
        stop.setOnClickListener(view -> stopService(new Intent(this, RecordingService.class)));
        content.addView(stop);
        status = addText(content, "");
        status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
    }

    /** Each of these vibrates in its own way, so checking one unchecks the rest. */
    private static void excludeOthers(CheckBox... boxes) {
        for (CheckBox box : boxes) {
            box.setOnCheckedChangeListener((view, checked) -> {
                for (CheckBox other : boxes) {
                    if (checked && other != view) {
                        other.setChecked(false);
                    }
                }
            });
        }
    }

    private RadioGroup addChoices(LinearLayout content, int orientation) {
        RadioGroup group = new RadioGroup(this);
        group.setOrientation(orientation);
        content.addView(group);
        return group;
    }

    private void addChoice(RadioGroup group, String label, String value) {
        RadioButton button = new RadioButton(this);
        button.setId(View.generateViewId());
        button.setText(label);
        button.setTag(value);
        button.setSaveEnabled(false);
        button.setMinHeight(Math.round(48 * getResources().getDisplayMetrics().density));
        boolean horizontal = group.getOrientation() == LinearLayout.HORIZONTAL;
        group.addView(button, new RadioGroup.LayoutParams(
                horizontal ? 0 : RadioGroup.LayoutParams.MATCH_PARENT,
                RadioGroup.LayoutParams.WRAP_CONTENT, horizontal ? 1 : 0));
    }

    private void showSituations() {
        String[] names = getResources().getStringArray(R.array.situations);
        int outcome = outcomes.indexOfChild(outcomes.findViewById(outcomes.getCheckedRadioButtonId()));
        int first = 0;
        for (int i = 0; i < outcome; i++) {
            first += SITUATIONS_PER_OUTCOME[i];
        }
        situations.clearCheck();
        situations.removeAllViews();
        for (int i = first; i < first + SITUATIONS_PER_OUTCOME[outcome]; i++) {
            addChoice(situations, names[i].replace("_무관", "").replace('_', ' '), names[i]);
        }
    }

    private void fillName() {
        View situation = situations.findViewById(situations.getCheckedRadioButtonId());
        View person = people.findViewById(people.getCheckedRadioButtonId());
        // A half-made choice must not leave the previous recording's name in place.
        name.setText(situation == null || person == null ? "" : situation.getTag() + "_" + person.getTag());
        name.setError(null);
    }

    private void setInputsEnabled(boolean enabled) {
        for (RadioGroup group : new RadioGroup[]{outcomes, situations, people}) {
            for (int i = 0; i < group.getChildCount(); i++) {
                group.getChildAt(i).setEnabled(enabled);
            }
        }
        name.setEnabled(enabled);
        ultrasound.setEnabled(enabled);
        vibration.setEnabled(enabled);
        reacting.setEnabled(enabled);
        ignoring.setEnabled(enabled);
        start.setEnabled(enabled);
    }

    @Override
    protected void onStart() {
        super.onStart();
        RecordingService.statusListeners.add(statusListener);
        refreshStatus();
    }

    @Override
    protected void onStop() {
        RecordingService.statusListeners.remove(statusListener);
        super.onStop();
    }

    private void startRecording() {
        if (name.getText().toString().trim().isEmpty()) {
            name.setError(getString(R.string.name_required));
            return;
        }
        if (ultrasound.isChecked()
                && !UltrasoundProbe.canReachTarget(getSystemService(AudioManager.class))) {
            status.setText(R.string.ultrasound_volume_required);
            return;
        }
        ArrayList<String> permissions = new ArrayList<>();
        if (getPackageManager().hasSystemFeature(PackageManager.FEATURE_MICROPHONE)) {
            addPermission(permissions, Manifest.permission.RECORD_AUDIO);
        }
        if (Build.VERSION.SDK_INT >= 33) {
            addPermission(permissions, Manifest.permission.POST_NOTIFICATIONS);
        }
        SensorManager sensors = getSystemService(SensorManager.class);
        if (hasSensor(sensors, Sensor.TYPE_STEP_COUNTER) || hasSensor(sensors, Sensor.TYPE_STEP_DETECTOR)) {
            addPermission(permissions, Manifest.permission.ACTIVITY_RECOGNITION);
        }
        if (hasSensor(sensors, Sensor.TYPE_HEART_RATE) || hasSensor(sensors, Sensor.TYPE_HEART_BEAT)) {
            addPermission(permissions, Build.VERSION.SDK_INT >= 36
                    ? HEART_RATE_PERMISSION : Manifest.permission.BODY_SENSORS);
        }
        if (!permissions.isEmpty()) {
            requestPermissions(permissions.toArray(new String[0]), SENSOR_PERMISSIONS);
            return;
        }
        launchRecording();
    }

    private void addPermission(ArrayList<String> permissions, String permission) {
        var preferences = getPreferences(MODE_PRIVATE);
        if (checkSelfPermission(permission) != PackageManager.PERMISSION_GRANTED
                && !preferences.getBoolean(permission, false)) {
            permissions.add(permission);
            preferences.edit().putBoolean(permission, true).apply();
        }
    }

    private boolean hasSensor(SensorManager sensors, int type) {
        return !sensors.getSensorList(type).isEmpty() || !sensors.getDynamicSensorList(type).isEmpty();
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(requestCode, permissions, results);
        if (requestCode == SENSOR_PERMISSIONS && results.length > 0) {
            launchRecording();
        }
    }

    private void launchRecording() {
        Intent intent = new Intent(this, RecordingService.class);
        String label = reacting.isChecked() ? "_반응" : ignoring.isChecked() ? "_무반응" : "";
        intent.putExtra(RecordingService.MEASUREMENT_NAME, name.getText().toString().trim() + label);
        intent.putExtra(RecordingService.ALERTS, !label.isEmpty());
        intent.putExtra(RecordingService.ULTRASOUND, ultrasound.isChecked());
        intent.putExtra(RecordingService.VIBRATION, vibration.isChecked());
        setInputsEnabled(false);
        status.setText(R.string.starting);
        try {
            startForegroundService(intent);
        } catch (IllegalStateException | SecurityException error) {
            setInputsEnabled(true);
            status.setText(R.string.start_error);
        }
    }

    private void refreshStatus() {
        boolean recording = RecordingService.recording;
        setInputsEnabled(!recording);
        stop.setEnabled(recording);
        status.setText(RecordingService.status == null
                ? getString(R.string.ready) : RecordingService.status);
    }

    private TextView addText(LinearLayout content, String text) {
        TextView view = new TextView(this);
        view.setText(text);
        view.setTextSize(16);
        content.addView(view);
        return view;
    }

}
