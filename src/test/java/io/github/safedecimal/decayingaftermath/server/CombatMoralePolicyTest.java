package io.github.safedecimal.decayingaftermath.server;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class CombatMoralePolicyTest {
    @Test void nighttimeExposureStartsAfterDuskAndEndsBeforeDawn() {
        assertFalse(ServerCombatMorale.isDarkNight(true, false, 12999, 0));
        assertTrue(ServerCombatMorale.isDarkNight(true, false, 13000, 4));
        assertTrue(ServerCombatMorale.isDarkNight(true, false, 22999, 4));
        assertFalse(ServerCombatMorale.isDarkNight(true, false, 23000, 0));
        assertTrue(ServerCombatMorale.isDarkNight(true, false, 24000L * 1000 + 18000, 0));
    }

    @Test void darkCavesAndStormsDuringDaytimeDoNotCountAsNighttimeExposure() {
        for (long clock : new long[] {0, 6000, 12000, 24000L * 1000 + 6000}) {
            assertFalse(ServerCombatMorale.isDarkNight(true, false, clock, 0));
        }
    }

    @Test void fixedTimeDimensionsAndBrightSheltersDoNotOvercomeFearOfDarkness() {
        assertFalse(ServerCombatMorale.isDarkNight(false, false, 18000, 0));
        assertFalse(ServerCombatMorale.isDarkNight(true, true, 18000, 0));
        assertFalse(ServerCombatMorale.isDarkNight(false, true, 18000, 0));
        assertFalse(ServerCombatMorale.isDarkNight(true, false, 18000, 5));
        assertFalse(ServerCombatMorale.isDarkNight(true, false, 18000, 15));
        assertTrue(ServerCombatMorale.isDarkNight(true, false, 18000, 4));
    }
}
