package io.github.safedecimal.decayingaftermath.client;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.random.RandomGenerator;

final class FourthWallThoughts {
    private static final int TICKS_PER_MINUTE = 60 * 20;
    static final int FIRST_DELAY = 20 * TICKS_PER_MINUTE;
    static final int MIN_DELAY = 35 * TICKS_PER_MINUTE;
    static final int MAX_DELAY = 55 * TICKS_PER_MINUTE;
    static final int VARIANTS = 36;
    private final RandomGenerator random;
    private final List<Integer> variants = new ArrayList<>(VARIANTS);
    private int remaining = FIRST_DELAY;
    private int next = VARIANTS;
    private int lastVariant = -1;

    FourthWallThoughts() {
        this(RandomGenerator.getDefault());
    }

    FourthWallThoughts(RandomGenerator random) {
        this.random = random;
        for (int variant = 0; variant < VARIANTS; variant++) variants.add(variant);
    }

    String tick(boolean gameplay, boolean idle) {
        if (!gameplay) return null;
        if (remaining > 0) remaining--;
        if (remaining > 0 || !idle) return null;
        if (next == VARIANTS) {
            Collections.shuffle(variants, random);
            if (variants.getFirst() == lastVariant) Collections.swap(variants, 0, 1);
            next = 0;
        }
        int variant = variants.get(next++);
        lastVariant = variant;
        remaining = random.nextInt(MIN_DELAY, MAX_DELAY + 1);
        return "abjection.thought.fourth_wall." + variant;
    }

    void reset() { remaining = FIRST_DELAY; }
}
