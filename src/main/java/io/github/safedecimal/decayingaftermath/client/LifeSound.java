package io.github.safedecimal.decayingaftermath.client;

import io.github.safedecimal.decayingaftermath.network.LifeStatePayload;

import java.util.Locale;

/** One private cue per event. The break and reassembly are timed inside the recordings. */
enum LifeSound {
    LIVES_ENABLED, LIFE_LOST, LAST_LIFE_LOST, LIFE_RESTORED,
    BERSERK_START, BERSERK_WARNING, BERSERK_END, CRISIS_CLICK;

    String id() { return name().toLowerCase(Locale.ROOT); }

    static LifeSound cue(LifeStatePayload previous, LifeStatePayload next) {
        if (!next.enabled() || previous != null && next.revision() <= previous.revision()) return null;
        return switch (next.event()) {
            case LifeStatePayload.ENABLED -> LIVES_ENABLED;
            case LifeStatePayload.LOST -> next.remaining() == 0 ? LAST_LIFE_LOST : LIFE_LOST;
            case LifeStatePayload.CHANGED -> previous != null && next.remaining() > previous.remaining()
                    ? LIFE_RESTORED : null;
            case LifeStatePayload.REFUSED -> BERSERK_START;
            case LifeStatePayload.BERSERK_WARNING -> BERSERK_WARNING;
            case LifeStatePayload.BERSERK_END -> BERSERK_END;
            default -> null;
        };
    }

    void play() {
        MedicalClient.sound(id(), this == CRISIS_CLICK ? .55f : .85f, 1f);
    }
}
