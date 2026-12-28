package io.github.safedecimal.decayingaftermath.client;

import io.github.safedecimal.decayingaftermath.medical.BodySnapshot;

final class RecoveryIndicator {
    private static final double IN_SECONDS = .65;
    private static final double OUT_SECONDS = .85;
    private double progress;
    private boolean showing;
    private BodySnapshot body;

    void advance(BodySnapshot current, boolean lastStandIntro, double seconds) {
        if (current.mode() == BodySnapshot.Mode.DEAD || lastStandIntro
                || current.mode() == BodySnapshot.Mode.LAST_STANDING) {
            reset();
            return;
        }
        showing = MedicalPresentationPolicy.sleepCircleAlpha(current, false) > 0;
        if (!showing && body != null && (body.mode() == BodySnapshot.Mode.DYING || body.cardiacArrest())) {
            reset(); // Never keep a fatal clock on screen after the server clears it.
            return;
        }
        if (showing) body = current;
        progress = sample(seconds);
        if (!showing && progress == 0) body = null;
    }

    double alpha(double seconds) {
        double fade = sample(seconds);
        return fade * fade * (3 - 2 * fade);
    }

    private double sample(double seconds) {
        return Math.clamp(progress + (showing ? seconds / IN_SECONDS : -seconds / OUT_SECONDS), 0, 1);
    }

    BodySnapshot body() { return body; }

    void reset() {
        progress = 0;
        showing = false;
        body = null;
    }
}
