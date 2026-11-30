package io.github.safedecimal.decayingaftermath.client;

final class FourthWallThoughts {
    static final int FIRST_DELAY = 10 * 20;
    static final int VARIANTS = 8;
    private int remaining = FIRST_DELAY;
    private int next;

    String tick(boolean gameplay, boolean idle) {
        if (!gameplay) return null;
        if (remaining > 0) remaining--;
        if (remaining > 0 || !idle) return null;
        int variant = next;
        next = (next + 1) % VARIANTS;
        remaining = (35 + variant * 7 % 19) * 20;
        return "abjection.thought.fourth_wall." + variant;
    }

    void reset() { remaining = FIRST_DELAY; next = 0; }
}
