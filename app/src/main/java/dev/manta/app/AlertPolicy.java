package dev.manta.app;

final class AlertPolicy {
    enum Situation { LOOKING, ON_BODY, AWAY_FROM_BODY, UNCERTAIN }

    enum Visual { NONE, BANNER, WAKE_SCREEN }

    // Alert methods the user picks, combined as bit flags. Saved in settings, so keep the values.
    static final int SCREEN = 1;
    static final int VIBRATION = 1 << 1;
    static final int SOUND = 1 << 2;
    static final int ALL_METHODS = SCREEN | VIBRATION | SOUND;

    /** Vibration is 0 (off) to 3 (strong). Sound is 0 (off) to 2 (loud). */
    record Alert(int vibration, int sound, Visual visual) {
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
     * In the dark, a carried phone may be in a pocket, so only a phone off the body wakes the screen.
     * Off the body, medium vibration and a soft sound stand in until the app can measure room noise.
     */
    static Alert choose(Situation situation, boolean moving, boolean dark, boolean meeting) {
        Alert alert = switch (situation) {
            case LOOKING -> new Alert(0, 0, Visual.BANNER);
            case ON_BODY -> new Alert(moving ? 3 : 1, 0, Visual.NONE);
            case AWAY_FROM_BODY -> new Alert(2, 1, dark ? Visual.WAKE_SCREEN : Visual.NONE);
            // Sensing never settled, so cover both a carried phone and one left on a desk.
            case UNCERTAIN -> new Alert(2, 1, Visual.WAKE_SCREEN);
        };
        return meeting ? new Alert(Math.min(alert.vibration(), 1), 0, alert.visual()) : alert;
    }

}
