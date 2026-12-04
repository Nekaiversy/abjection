package io.github.safedecimal.decayingaftermath.medical;

/** Short-term exertion follows movement; medical reserves still decide whether sprinting is possible. */
public final class StaminaBreathing {
    public enum Intensity { LIGHT, MEDIUM, HEAVY }
    public enum Phase { INHALE, EXHALE }
    public record Breath(Intensity intensity, Phase phase) {}

    private float exertion;
    private Intensity intensity;
    private Phase phase = Phase.INHALE;
    private int waitTicks;

    public Breath tick(BodySnapshot body, boolean moving, boolean sprinting, boolean allowed) {
        if (!allowed || body == null || body.mode() != BodySnapshot.Mode.CONSCIOUS
                || body.voluntarySleeping() || body.cardiacArrest()) {
            reset();
            return null;
        }
        float load = 1 + Math.clamp(body.survival().encumbrance(), 0, 2) * .35f;
        exertion = Math.clamp(exertion + (moving && sprinting ? .0025f * load : moving ? -.0008f : -.0018f), 0, 1);
        float reserveStrain = Math.clamp((.65f - body.energy()) / .65f, 0, 1);
        float oxygenStrain = Math.clamp((.85f - body.oxygen()) / .65f, 0, 1);
        float strain = Math.max(exertion, Math.max(reserveStrain, oxygenStrain));
        Intensity previous = intensity;
        intensity = select(strain, intensity);
        if (waitTicks > 0) waitTicks--;
        if (intensity == null) {
            phase = Phase.INHALE;
            return null;
        }
        if (previous == null && waitTicks == 0) phase = Phase.INHALE;
        if (waitTicks > 0) return null;
        Breath result = new Breath(intensity, phase);
        phase = phase == Phase.INHALE ? Phase.EXHALE : Phase.INHALE;
        waitTicks = minimumInterval(intensity);
        return result;
    }

    /** Called with the selected clip's full duration so even long variants cannot overlap. */
    public void played(int durationTicks) {
        waitTicks = Math.max(waitTicks, Math.clamp(durationTicks, 1, 200) + 2);
    }

    private static Intensity select(float strain, Intensity previous) {
        if (strain >= .70f || previous == Intensity.HEAVY && strain >= .58f) return Intensity.HEAVY;
        if (strain >= .38f || previous != null && previous != Intensity.LIGHT && strain >= .28f) return Intensity.MEDIUM;
        if (strain >= .10f || previous != null && strain >= .045f) return Intensity.LIGHT;
        return null;
    }

    private static int minimumInterval(Intensity intensity) {
        return switch (intensity) {
            case LIGHT -> 21;
            case MEDIUM -> 15;
            case HEAVY -> 10;
        };
    }

    public float exertion() { return exertion; }
    public Intensity intensity() { return intensity; }
    public int waitTicks() { return waitTicks; }
    public void reset() { exertion = 0; intensity = null; phase = Phase.INHALE; waitTicks = 0; }
}
