package io.github.safedecimal.decayingaftermath.medical;

/** Pure backpack rules kept separate so the lifetime and tear behaviour can be tested without Minecraft. */
public final class BackpackPolicy {
    public static final int SLOT_COUNT = 27;
    public static final float TEAR_LOAD_MULTIPLIER = 1.5f;
    public static final float TEAR_CHANCE_PER_SECOND = .0025f;

    private BackpackPolicy() {}

    public static boolean overloaded(float load, float capacity) {
        return Float.isFinite(load) && Float.isFinite(capacity) && capacity > 0
                && load >= capacity * TEAR_LOAD_MULTIPLIER;
    }

    public static boolean shouldTear(float load, float capacity, float random) {
        return overloaded(load, capacity) && Float.isFinite(random)
                && random >= 0 && random < TEAR_CHANCE_PER_SECOND;
    }
}
