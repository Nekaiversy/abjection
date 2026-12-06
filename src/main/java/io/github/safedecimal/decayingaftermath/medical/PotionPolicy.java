package io.github.safedecimal.decayingaftermath.medical;

import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;

/** Shared, testable policy for potion hydration and medical effects. */
public final class PotionPolicy {
    public static final String WASTED_HEALING_THOUGHT = "It's seems didn't help..";
    public static final String WASTED_HEALING_THOUGHT_KEY = "abjection.thought.healing_potion_wasted";
    private PotionPolicy() {}
    public static boolean isMedical(boolean instantHealing, boolean regeneration) {
        return instantHealing || regeneration;
    }
    public static boolean permitsHealing(boolean medical, boolean appliedToBody) {
        return !medical || appliedToBody;
    }
    public static boolean emitsThought(boolean medical, boolean finishedDrinking) {
        return medical && finishedDrinking;
    }
    public static boolean restoresHydration(PotionContents contents) {
        return contents.potion().filter(Potions.WATER::equals).isPresent();
    }
}
