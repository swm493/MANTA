package dev.manta.app;

final class AlertPolicy {
    // Alert methods the user picks, combined as bit flags. Saved in settings, so keep the values. 1 used to wake the
    // screen (until 2026-12-22) and may still be saved.
    static final int VIBRATION = 1 << 1;
    static final int SOUND = 1 << 2;
    static final int ALL_METHODS = VIBRATION | SOUND;

    /** Loudest sound, as a share of the user's notification volume. Heard well from a pocket (user, 2026-12-21). */
    static final double LOUDEST = 0.7;
    // Starting values set by hand. On a desk 50% was too loud with music playing (user, 2026-12-21).
    // 25% should stand out 1 m away in a quiet room, worked out from 70% measured there (2026-12-23).
    private static final double SOFTEST_IN_LIGHT = 0.25;
    private static final double LOUDEST_IN_LIGHT = 0.4;
    private static final double MEETING_VIBRATION = 0.3;
    private static final double DARK_LUX = 5;
    // A quiet room read -65 dBFS on P1's phone and one with laptop music -55 (2026-12-21).
    private static final double QUIET_DBFS = -65;
    private static final double NOISY_DBFS = -40;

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

    /** Whether a lit screen would stand out. False without a light reading. */
    static boolean dark(double lux) {
        return lux <= DARK_LUX;
    }

    /**
     * Share of the user's notification volume. Cloth may cover a phone in the dark, so it rings loudest there, also
     * without a light reading. Otherwise it follows the sound level around, in dBFS, or NaN if unknown.
     */
    static double volume(double ambient, double lux) {
        if (dark(lux) || Double.isNaN(lux)) {
            return LOUDEST;
        }
        double noise = Double.isNaN(ambient) ? 0.5
                : Math.max(0, Math.min(1, (ambient - QUIET_DBFS) / (NOISY_DBFS - QUIET_DBFS)));
        return SOFTEST_IN_LIGHT + noise * (LOUDEST_IN_LIGHT - SOFTEST_IN_LIGHT);
    }

    /** Samsung's getStreamVolumeDb returns a linear gain up to 1, while real decibels are never above 0. */
    static double volumeDecibels(int index, double reported) {
        if (index == 0) {
            return MUTED_DECIBELS;
        }
        return Math.max(MUTED_DECIBELS, reported > 0 ? 20 * Math.log10(reported) : reported);
    }
}
