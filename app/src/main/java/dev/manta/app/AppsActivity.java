package dev.manta.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.widget.ArrayAdapter;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;

import java.text.Collator;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/** Lets the user choose which apps to leave to MANTA and which alert methods it may use for them. */
public final class AppsActivity extends Activity {
    private record App(String packageName, String name) {}

    private AppSettings settings;
    private ListView list;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        settings = new AppSettings(this);
        list = new ListView(this);
        list.setOnApplyWindowInsetsListener((view, insets) -> {
            var bars = insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
            view.setPadding(bars.left, bars.top, bars.right, bars.bottom);
            return insets;
        });
        TextView header = new TextView(this);
        header.setText(R.string.apps_instructions);
        header.setTextSize(16);
        int padding = padding();
        header.setPadding(padding, padding, padding, padding);
        list.addHeaderView(header, null, false);
        list.setAdapter(null);
        setContentView(list);

        // Reading every app's name is slow.
        new Thread(() -> {
            List<App> apps = installedApps();
            runOnUiThread(() -> show(apps));
        }).start();
    }

    private List<App> installedApps() {
        PackageManager packages = getPackageManager();
        Map<String, App> apps = new TreeMap<>(); // An app can have several launcher icons.
        for (var icon : packages.queryIntentActivities(
                new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)) {
            var info = icon.activityInfo.applicationInfo;
            if (!info.packageName.equals(getPackageName())) {
                apps.computeIfAbsent(info.packageName, name -> new App(name, info.loadLabel(packages).toString()));
            }
        }
        List<App> sorted = new ArrayList<>(apps.values());
        Collator order = Collator.getInstance();
        sorted.sort((a, b) -> order.compare(a.name(), b.name()));
        return sorted;
    }

    private void show(List<App> apps) {
        ArrayAdapter<App> adapter = new ArrayAdapter<>(this, android.R.layout.simple_list_item_2,
                android.R.id.text1, apps) {
            @Override
            public View getView(int position, View recycled, ViewGroup parent) {
                View row = super.getView(position, recycled, parent);
                App app = getItem(position);
                row.<TextView>findViewById(android.R.id.text1).setText(app.name());
                row.<TextView>findViewById(android.R.id.text2).setText(describe(settings.methods(app.packageName())));
                return row;
            }
        };
        list.setAdapter(adapter);
        list.setOnItemClickListener((parent, view, position, id) -> {
            if (parent.getItemAtPosition(position) instanceof App app) {
                edit(app, adapter);
            }
        });
    }

    private String describe(int methods) {
        if (methods == AppSettings.PHONE_DEFAULT) {
            return getString(R.string.phone_default);
        }
        String[] names = getResources().getStringArray(R.array.methods);
        List<String> chosen = new ArrayList<>();
        for (int i = 0; i < names.length; i++) {
            if ((methods & AlertPolicy.VIBRATION << i) != 0) {
                chosen.add(names[i]);
            }
        }
        return getString(R.string.left_to_manta,
                chosen.isEmpty() ? getString(R.string.no_methods) : String.join(", ", chosen));
    }

    private void edit(App app, ArrayAdapter<App> adapter) {
        int saved = settings.methods(app.packageName());
        boolean left = saved != AppSettings.PHONE_DEFAULT;
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(padding(), padding(), padding(), 0);
        CheckBox leave = new CheckBox(this);
        leave.setText(R.string.leave_to_manta);
        leave.setChecked(left);
        content.addView(leave);
        MethodBoxes methods = new MethodBoxes(content, left ? saved : AlertPolicy.ALL_METHODS);
        methods.setEnabled(left);
        leave.setOnCheckedChangeListener((view, checked) -> methods.setEnabled(checked));
        new AlertDialog.Builder(this)
                .setTitle(app.name())
                .setView(content)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(android.R.string.ok, (dialog, button) -> {
                    settings.save(app.packageName(),
                            leave.isChecked() ? methods.methods() : AppSettings.PHONE_DEFAULT);
                    adapter.notifyDataSetChanged();
                })
                .show();
    }

    private int padding() {
        return Math.round(20 * getResources().getDisplayMetrics().density);
    }
}
