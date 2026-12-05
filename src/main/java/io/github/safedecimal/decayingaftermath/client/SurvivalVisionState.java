package io.github.safedecimal.decayingaftermath.client;

/** Holds eased, render-frame values for the continuous survival post effect. */
final class SurvivalVisionState {
    private static final Values NEUTRAL = new Values(2f, 0f, 0f);
    private static final float ENTER_SECONDS = 0.18f;
    private static final float EXIT_SECONDS = 0.32f;

    private Values target = NEUTRAL;
    private Values current = NEUTRAL;

    void setTarget(float pixelSize, float pixelAmount, float blurRadius) {
        setTarget(pixelSize, pixelAmount, blurRadius, 0f);
    }

    void setTarget(float pixelSize, float pixelAmount, float blurRadius, float vignette) {
        float amount = clamp(pixelAmount, 0f, 1f);
        this.target = new Values(amount == 0f ? 2f : clamp(pixelSize, 2f, 9f), amount, clamp(blurRadius, 0f, 7f),
                clamp(vignette, 0f, 1f));
    }

    void clearTarget() {
        this.target = NEUTRAL;
    }

    void reset() { target = current = NEUTRAL; }

    void advance(float elapsedSeconds) {
        if (!Float.isFinite(elapsedSeconds) || elapsedSeconds <= 0f) return;
        float dt = Math.min(elapsedSeconds, 0.25f);
        boolean entering = target.pixelAmount() > current.pixelAmount() || target.blurRadius() > current.blurRadius()
                || target.vignette() > current.vignette();
        float alpha = 1f - (float) Math.exp(-dt / (entering ? ENTER_SECONDS : EXIT_SECONDS));
        current = new Values(
                approach(current.pixelSize(), target.pixelSize(), alpha),
                approach(current.pixelAmount(), target.pixelAmount(), alpha),
                approach(current.blurRadius(), target.blurRadius(), alpha),
                approach(current.vignette(), target.vignette(), alpha));
        if (Math.abs(current.pixelAmount() - target.pixelAmount()) < 0.001f
                && Math.abs(current.blurRadius() - target.blurRadius()) < 0.001f
                && Math.abs(current.pixelSize() - target.pixelSize()) < 0.01f
                && Math.abs(current.vignette() - target.vignette()) < 0.001f) {
            current = target;
        }
    }

    boolean active() {
        return current.pixelAmount() > 0.001f || current.blurRadius() > 0.001f || current.vignette() > 0.001f
                // Breath intensity shares the exact onset boundary: even the first gentle
                // impairment must render instead of leaving medium breaths over a clear lens.
                || target.pixelAmount() > 0f || target.blurRadius() > 0f || target.vignette() > 0f;
    }

    Values current() { return current; }
    Values target() { return target; }

    private static float approach(float from, float to, float alpha) { return from + (to - from) * alpha; }
    private static float clamp(float value, float min, float max) {
        return Float.isFinite(value) ? Math.clamp(value, min, max) : min;
    }

    record Values(float pixelSize, float pixelAmount, float blurRadius, float vignette) {
        Values(float pixelSize, float pixelAmount, float blurRadius) { this(pixelSize, pixelAmount, blurRadius, 0f); }
    }
}
