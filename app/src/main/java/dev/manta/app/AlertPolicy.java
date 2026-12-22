package dev.manta.app;

final class AlertPolicy {
    // Alert methods the user picks, combined as bit flags. Saved in settings, so keep the values. 1 used to wake the
    // screen (until 2026-12-22) and may still be saved.
    static final int VIBRATION = 1 << 1;
    static final int SOUND = 1 << 2;
    static final int ALL_METHODS = VIBRATION | SOUND;

    /**
     * As loud as the phone's notification volume set to this share of its steps, whatever the user has set (user,
     * 2026-12-23). Only the silent and vibrate modes, do not disturb and a volume of 0 keep it quiet.
     */
    static final double SOUND_VOLUME = 0.7;
    private static final double MEETING_VIBRATION = 0.3;
    private static final double MUTED_DECIBELS = -96;

    /** Vibration is the share of the strongest amplitude, and sound whether to ring if nobody reacts. */
    record Alert(double vibration, boolean sound) {
        /** Drops the methods that are not in the flags. */
        Alert using(int methods) {
            return new Alert((methods & VIBRATION) != 0 ? vibration : 0, (methods & SOUND) != 0 && sound);
        }

        Alert limitedBy(boolean doNotDisturb, boolean silent, boolean vibrateOnly) {
            return new Alert(doNotDisturb || silent ? 0 : vibration,
                    !doNotDisturb && !silent && !vibrateOnly && sound);
        }
    }

    private AlertPolicy() {
    }

    /**
     * No sensor tells for sure where the phone is, so every place gets the same alert (2026-12-22). Vibration is full
     * because 60% went unnoticed in a pocket. A phone in use shows the other app's banner, which is enough.
     */
    static Alert choose(boolean inUse, boolean meeting) {
        return inUse ? new Alert(0, false) : meeting ? new Alert(MEETING_VIBRATION, false) : new Alert(1, true);
    }

    /** Samsung's getStreamVolumeDb returns a linear gain up to 1, while real decibels are never above 0. */
    static double volumeDecibels(int index, double reported) {
        if (index == 0) {
            return MUTED_DECIBELS;
        }
        return Math.max(MUTED_DECIBELS, reported > 0 ? 20 * Math.log10(reported) : reported);
    }
}
