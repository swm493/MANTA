package dev.manta.app;

final class AlertPolicy {
    /** HELD touches the skin, OUTSIDE lies in the open, and INSIDE is in a pocket, bag or coat. */
    enum Situation { LOOKING, HELD, OUTSIDE, INSIDE, UNCERTAIN }

    enum Visual { NONE, BANNER, WAKE_SCREEN }

    // Alert methods the user picks, combined as bit flags. Saved in settings, so keep the values.
    static final int SCREEN = 1;
    static final int VIBRATION = 1 << 1;
    static final int SOUND = 1 << 2;
    static final int ALL_METHODS = SCREEN | VIBRATION | SOUND;

    // Starting values set by hand. Below WEAK an alert could go unnoticed.
    static final double WEAK = 0.3;
    static final double MEDIUM = 0.6;
    // On a desk 50% was too loud with music playing (user, 2026-12-21).
    private static final double SOFTEST_OUTSIDE = 0.05;
    private static final double LOUDEST_OUTSIDE = 0.4;
    private static final double INSIDE_SOUND = 0.7;
    // Hands held still read up to 1.2 m/s² and walking ones from 2.9 (2026-12-21).
    private static final double STILL_ACCELERATION = 0.5;
    private static final double WALKING_ACCELERATION = 3.5;
    // A quiet room read -65 dBFS on P1's phone and one with laptop music -55 (2026-12-21).
    private static final double QUIET_DBFS = -65;
    private static final double NOISY_DBFS = -40;

    private static final double MUTED_DECIBELS = -96;

    /**
     * Vibration is the share of the strongest amplitude, and sound the share of the user's notification volume.
     * 0 is off.
     */
    record Alert(double vibration, double sound, Visual visual) {
        /** Drops the methods that are not in the flags. Banners come from the other app, so they stay. */
        Alert using(int methods) {
            return new Alert((methods & VIBRATION) != 0 ? vibration : 0, (methods & SOUND) != 0 ? sound : 0,
                    (methods & SCREEN) == 0 && visual == Visual.WAKE_SCREEN ? Visual.BANNER : visual);
        }

        Alert limitedBy(boolean doNotDisturb, boolean silent, boolean vibrateOnly) {
            return new Alert(doNotDisturb || silent ? 0 : vibration,
                    doNotDisturb || silent || vibrateOnly ? 0 : sound,
                    doNotDisturb && visual == Visual.WAKE_SCREEN ? Visual.BANNER : visual);
        }
    }

    private AlertPolicy() {
    }

    /**
     * Only a phone touching the skin counts as held (2026-12-21). In a pocket or bag only sound is sure to be
     * noticed, so it rings louder than outside. The screen wakes only where the dark makes it stand out and
     * someone could see it. Acceleration is the RMS in m/s² and ambient the sound level in dBFS, or NaN if unknown.
     */
    static Alert choose(Situation situation, double acceleration, double ambient, boolean dark, boolean meeting) {
        double motion = share(acceleration, STILL_ACCELERATION, WALKING_ACCELERATION);
        double noise = share(ambient, QUIET_DBFS, NOISY_DBFS);
        Alert alert = switch (situation) {
            case LOOKING -> new Alert(0, 0, Visual.BANNER);
            case HELD -> new Alert(between(WEAK, 1, motion), 0, dark ? Visual.WAKE_SCREEN : Visual.NONE);
            case OUTSIDE -> new Alert(between(WEAK, 1, noise), between(SOFTEST_OUTSIDE, LOUDEST_OUTSIDE, noise),
                    dark ? Visual.WAKE_SCREEN : Visual.NONE);
            case INSIDE -> new Alert(1, INSIDE_SOUND, Visual.NONE);
            // Sensing never settled, so cover both a carried phone and one left on a desk.
            case UNCERTAIN -> new Alert(MEDIUM, WEAK, Visual.WAKE_SCREEN);
        };
        return meeting ? new Alert(Math.min(alert.vibration(), WEAK), 0, alert.visual()) : alert;
    }

    /**
     * Whether to vibrate first and ring only if nobody turns the screen on. A hand in the dark is easily taken for a
     * pocket, and this keeps the phone quiet for whoever is holding it (2026-12-21). A screen that is already on
     * cannot show a reaction, and without vibration there is nothing to react to.
     */
    static boolean soundWaits(Situation situation, Alert alert, boolean screenOn) {
        return situation == Situation.INSIDE && alert.sound() > 0 && alert.vibration() > 0 && !screenOn;
    }

    /** Where the value lies from low (0) to high (1). Halfway if unknown. */
    private static double share(double value, double low, double high) {
        return Double.isNaN(value) ? 0.5 : Math.max(0, Math.min(1, (value - low) / (high - low)));
    }

    private static double between(double low, double high, double share) {
        return low + share * (high - low);
    }

    /** Samsung's getStreamVolumeDb returns a linear gain up to 1, while real decibels are never above 0. */
    static double volumeDecibels(int index, double reported) {
        if (index == 0) {
            return MUTED_DECIBELS;
        }
        return Math.max(MUTED_DECIBELS, reported > 0 ? 20 * Math.log10(reported) : reported);
    }
}
