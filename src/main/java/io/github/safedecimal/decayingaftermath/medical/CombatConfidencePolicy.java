package io.github.safedecimal.decayingaftermath.medical;

/** Learning to feel safe depends on surviving comfortably, rather than the number of bodies. */
public final class CombatConfidencePolicy {
    private CombatConfidencePolicy() {}

    public static float suffering(BodySnapshot body) {
        if (body.mode() != BodySnapshot.Mode.CONSCIOUS || body.cardiacArrest()) return 1;
        float strain = Math.max(body.pain(), (1 - body.condition()) / .7f);
        strain = Math.max(strain, (1 - body.blood()) / .55f);
        strain = Math.max(strain, (1 - body.oxygen()) / .45f);
        strain = Math.max(strain, (1 - body.consciousness()) / .65f);
        strain = Math.max(strain, (1 - body.energy()) / .8f);
        strain = Math.max(strain, body.survival().fatigue());
        for (BodySnapshot.PartSnapshot part : body.parts()) {
            strain = Math.max(strain, part.pain());
            strain = Math.max(strain, (1 - part.integrity()) * .8f);
            strain = Math.max(strain, part.bleeding() / .2f);
            strain = Math.max(strain, part.internalBleeding() / .2f);
            strain = Math.max(strain, part.burn() / .6f);
            if (part.fractured()) strain = Math.max(strain, .6f);
        }
        return unit(strain);
    }

    public static float confidenceGain(float confidence, float suffering, CharacterProfile profile) {
        CharacterProfile actual = profile == null ? CharacterProfile.DEFAULT : profile;
        float resilience = Math.clamp(1 / actual.trait().traumaShockFactor, .75f, 1.25f);
        float safe = 1 - unit(suffering);
        float survivalPenalty = .02f + .98f * safe * safe * safe;
        return .004f * (.65f + 1.1f * unit(confidence)) * survivalPenalty * resilience;
    }

    private static float unit(float value) {
        return Float.isFinite(value) ? Math.clamp(value, 0, 1) : 1;
    }
}
