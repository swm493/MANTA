package dev.manta.app;

import android.widget.CheckBox;
import android.widget.LinearLayout;

/** One checkbox for each AlertPolicy method flag. */
final class MethodBoxes {
    private final CheckBox[] boxes;

    MethodBoxes(LinearLayout parent, int methods) {
        String[] names = parent.getResources().getStringArray(R.array.methods);
        boxes = new CheckBox[names.length];
        for (int i = 0; i < names.length; i++) {
            boxes[i] = new CheckBox(parent.getContext());
            boxes[i].setText(names[i]);
            boxes[i].setChecked((methods & AlertPolicy.VIBRATION << i) != 0);
            parent.addView(boxes[i]);
        }
    }

    int methods() {
        int methods = 0;
        for (int i = 0; i < boxes.length; i++) {
            methods |= boxes[i].isChecked() ? AlertPolicy.VIBRATION << i : 0;
        }
        return methods;
    }

    void setEnabled(boolean enabled) {
        for (CheckBox box : boxes) {
            box.setEnabled(enabled);
        }
    }
}
