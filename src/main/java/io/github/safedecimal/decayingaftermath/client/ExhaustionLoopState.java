package io.github.safedecimal.decayingaftermath.client;

import io.github.safedecimal.decayingaftermath.medical.BodySnapshot;

/** Supplied exhaustion ambience becomes audible below 60% reserves, independently of voice clips. */
final class ExhaustionLoopState {
    static final float START_ENERGY = .60f;

    private ExhaustionLoopState() {}

    static float volume(BodySnapshot body, boolean suppressed) {
        if (suppressed || body == null || body.mode() != BodySnapshot.Mode.CONSCIOUS
                || body.voluntarySleeping() || body.cardiacArrest() || !Float.isFinite(body.energy())) return 0f;
        float strain = Math.clamp((START_ENERGY - body.energy()) / START_ENERGY, 0f, 1f);
        return .32f * strain * strain * (3f - 2f * strain);
    }
}
