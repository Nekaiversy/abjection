package io.github.safedecimal.decayingaftermath.compat;

/** Work in the pack's own game units. Light arms keep their declared timings. */
public final class GunHandling {
    private GunHandling() {}

    public static float draw(float seconds, float weight) {
        return delay(seconds, weight, .11f, 2.0f);
    }

    public static float aim(float seconds, float weight) {
        return delay(seconds, weight, .085f, 1.35f);
    }

    private static float delay(float seconds, float weight, float slope, float maximum) {
        if (!Float.isFinite(seconds) || seconds <= 0 || !Float.isFinite(weight) || weight <= 2.5f) return seconds;
        float extra = weight - 2.5f;
        return seconds + Math.min(maximum, slope * extra * (.65f + .045f * extra));
    }
}
