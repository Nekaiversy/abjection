package io.github.safedecimal.decayingaftermath.client;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class SurvivalPerceptionTest {
    @Test void audioChangesAtTheDisplayedMinusEightyAndNotBeforeIt() {
        assertFalse(SurvivalPerception.distorted(-79));
        assertEquals(1f, SurvivalPerception.detune(1f, -79, 0, false));
        assertTrue(SurvivalPerception.distorted(-80));
        float dry = SurvivalPerception.detune(1f, -80, 0, false);
        assertTrue(dry < 1f);
        assertTrue(SurvivalPerception.detune(1f, -80, 0, true) > 1f);
        assertNotEquals(dry, SurvivalPerception.detune(1f, -80, .2, false));
        assertTrue(SurvivalPerception.detune(1f, -100, 0, false) < dry);
    }

    @Test void skyGlowOnlyAppearsNearTheLowestMood() {
        assertEquals(0f, SurvivalPerception.skyGlow(-94));
        assertTrue(SurvivalPerception.skyGlow(-95) > 0);
        assertEquals(1f, SurvivalPerception.skyGlow(-100));
    }
}
