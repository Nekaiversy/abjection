package io.github.safedecimal.decayingaftermath.medical;

/** Each side times its own short sequence. No player identity or clock is read from the wire. */
public final class CrisisConfirmation {
    public static final int REQUIRED = 3;
    public static final long TIMEOUT_NANOS = 5_000_000_000L;
    private long lastPress;
    private int presses;

    public static boolean eligible(BodySnapshot body) {
        if (body == null || body.voluntarySleeping() || body.mode() == BodySnapshot.Mode.DEAD
                || body.mode() == BodySnapshot.Mode.LAST_STANDING) return false;
        return body.cardiacArrest() || body.mode() == BodySnapshot.Mode.DYING
                && MedicalDeathPolicy.crisis(body) != MedicalDeathPolicy.Crisis.NONE;
    }

    public int count(long now) {
        if (now - lastPress >= TIMEOUT_NANOS) presses = 0;
        return presses;
    }

    /** A confirmed server countdown uses simulation ticks, independent of the click timeout. */
    public boolean keep(boolean crisis, boolean countingDown, long now) {
        return crisis && (countingDown ? presses == REQUIRED : count(now) > 0);
    }

    public boolean press(int step, long now) {
        int current = count(now);
        if (current == REQUIRED) return false;
        if (step != 1 && (step != current + 1 || step > REQUIRED)) {
            presses = 0;
            return false;
        }
        presses = step;
        lastPress = now;
        return true;
    }
}
