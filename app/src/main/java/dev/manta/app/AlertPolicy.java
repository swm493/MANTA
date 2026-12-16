package dev.manta.app;

final class AlertPolicy {
    enum Situation { LOOKING, ON_BODY, AWAY_FROM_BODY, UNCERTAIN }

    enum Mode { AUTO, VISUAL, VIBRATE, SOUND_AND_VIBRATE }

    enum Visual { NONE, BANNER, WAKE_SCREEN }

    /** Vibration is 0 (off) to 3 (strong). Sound is 0 (off) to 2 (loud). */
    record Alert(int vibration, int sound, Visual visual) {
        Alert limitedBy(boolean doNotDisturb, boolean silent, boolean vibrateOnly) {
            return new Alert(doNotDisturb || silent ? 0 : vibration,
                    doNotDisturb || silent || vibrateOnly ? 0 : sound,
                    doNotDisturb && visual == Visual.WAKE_SCREEN ? Visual.BANNER : visual);
        }
    }

    private AlertPolicy() {
    }

    static Alert choose(Mode mode, Mode fallback, Situation situation, boolean meeting, boolean important) {
        if (mode != Mode.AUTO) {
            return fixed(mode);
        }
        Alert alert = switch (situation) {
            case LOOKING -> new Alert(important ? 1 : 0, 0, Visual.BANNER);
            case ON_BODY -> new Alert(important ? 3 : 2, important ? 1 : 0, Visual.NONE);
            case AWAY_FROM_BODY -> new Alert(important ? 2 : 0, important ? 2 : 1, Visual.WAKE_SCREEN);
            case UNCERTAIN -> fixed(fallback);
        };
        return meeting ? new Alert(Math.min(alert.vibration(), 1), 0, alert.visual()) : alert;
    }

    private static Alert fixed(Mode mode) {
        return switch (mode) {
            case VISUAL -> new Alert(0, 0, Visual.BANNER);
            case VIBRATE -> new Alert(2, 0, Visual.BANNER);
            case SOUND_AND_VIBRATE -> new Alert(2, 2, Visual.BANNER);
            case AUTO -> throw new IllegalArgumentException("AUTO is not a fixed mode");
        };
    }
}
