package io.github.safedecimal.decayingaftermath.medical;

import org.junit.jupiter.api.Test;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import java.util.List;
import java.util.Optional;
import static org.junit.jupiter.api.Assertions.*;

class PotionPolicyTest {
    @Test void medicinalEffectsRequireBodyApplication() {
        assertTrue(PotionPolicy.isMedical(true, false));
        assertTrue(PotionPolicy.isMedical(false, true));
        assertFalse(PotionPolicy.isMedical(false, false));
        assertFalse(PotionPolicy.permitsHealing(true, false));
        assertTrue(PotionPolicy.permitsHealing(true, true));
    }
    @Test void thoughtOccursOnlyAfterCompletedMedicinalDrink() {
        assertFalse(PotionPolicy.emitsThought(true, false));
        assertFalse(PotionPolicy.emitsThought(false, true));
        assertTrue(PotionPolicy.emitsThought(true, true));
        assertEquals("It's seems didn't help..", PotionPolicy.WASTED_HEALING_THOUGHT);
    }

    @Test void onlyVanillaWaterPotionRestoresHydration() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
        var water = new PotionContents(Optional.of(Potions.WATER), Optional.empty(), List.of(), Optional.empty());
        var unassigned = new PotionContents(Optional.empty(), Optional.empty(), List.of(), Optional.empty());
        assertTrue(PotionPolicy.restoresHydration(water));
        assertFalse(PotionPolicy.restoresHydration(unassigned));
    }
}
