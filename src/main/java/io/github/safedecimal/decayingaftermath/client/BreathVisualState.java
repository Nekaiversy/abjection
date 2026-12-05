package io.github.safedecimal.decayingaftermath.client;

/** Follows only the inhale/exhale clips selected by the server, with no independent oscillator. */
final class BreathVisualState {
    private int direction;
    private float duration;
    private float elapsed;

    void start(int breathPhase, int durationTicks) {
        if ((breathPhase != 1 && breathPhase != 2) || durationTicks <= 0 || durationTicks > 200) {
            reset();
            return;
        }
        direction = breathPhase;
        duration = durationTicks / 20f;
        elapsed = 0f;
    }

    void advance(float seconds) {
        if (direction == 0 || !Float.isFinite(seconds) || seconds <= 0f) return;
        elapsed += seconds;
        // Hold the end of a half-cycle across the server's inter-clip pause, then clear stale timing.
        if (elapsed > duration + 1.2f) reset();
    }

    float phase() {
        if (direction == 0) return -1f;
        float progress = Math.clamp(elapsed / duration, 0f, 1f);
        return (direction == 1 ? 0f : .5f) + progress * .5f;
    }

    void reset() { direction = 0; duration = 0f; elapsed = 0f; }
}
