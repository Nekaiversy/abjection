package io.github.safedecimal.decayingaftermath.medical;

import java.util.Set;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class DarknessExposureTest {
    private static final CharacterProfile FEARFUL = new CharacterProfile(
            CharacterProfile.PersonalityTrait.PRAGMATIC, Set.of(CharacterProfile.Phobia.NYCTOPHOBIA),
            Set.of(), Set.of());

    private static BodyEnvironment environment(int light, boolean campfire, boolean protectedFromDarkness, int threats) {
        return new BodyEnvironment(20, .25f, false, true, false, false, false, 0, 48,
                true, true, light, false, campfire, false, false, threats, 0, 0, true,
                false, false, false, protectedFromDarkness);
    }

    private static void advance(MentalHealthModel model, BodyEnvironment env) {
        for (int i = 0; i < 100; i++) model.tick(env, 0, 0, 0, 1, 0, 37, 0, true, FEARFUL, false);
    }

    @Test void lightAndShelterStopFearAndItsStressWithoutCuringIt() {
        for (var safe : new BodyEnvironment[]{environment(5, false, false, 0),
                environment(0, true, false, 0), environment(0, false, true, 0)}) {
            var model = new MentalHealthModel();
            model.adminSetMood(0);
            advance(model, safe);
            assertEquals(0, model.activeFactors() & (MoodFactors.PHOBIA | MoodFactors.DARKNESS | MoodFactors.HOSTILES));
            assertEquals(0f, model.situationalStress());
            assertEquals(0f, model.lightDeficit());
            assertTrue(model.moodReserve() >= 0);
            float before = model.moodReserve();
            advance(model, environment(4, false, false, 0));
            assertNotEquals(0, model.activeFactors() & MoodFactors.PHOBIA);
            assertTrue(model.moodReserve() < before);
            assertTrue(model.situationalStress() > 0);
            float stress = model.situationalStress();
            advance(model, safe);
            assertTrue(model.situationalStress() < stress);
            assertEquals(0, model.activeFactors() & MoodFactors.PHOBIA);
            assertFalse(model.nyctophobiaOvercome());
        }
    }

    @Test void dimBlockLightDoesNotHideRealThreats() {
        var model = new MentalHealthModel();
        advance(model, environment(2, false, true, 1));
        assertNotEquals(0, model.activeFactors() & MoodFactors.HOSTILES);
        assertEquals(0, model.activeFactors() & (MoodFactors.DARKNESS | MoodFactors.PHOBIA));
        assertTrue(model.situationalStress() > 0);
    }

    @Test void traumaCannotImprintFearInSafetyButCanInExposedDarkness() {
        var model = new MentalHealthModel();
        assertNull(model.evaluateTraumaComplication(environment(0, false, true, 0),
                CharacterProfile.DEFAULT, .5f, false, false, false, false));
        assertNotNull(model.evaluateTraumaComplication(environment(0, false, false, 0),
                CharacterProfile.DEFAULT, .5f, false, false, false, false));
        assertNotEquals(0, model.acquiredPhobiasMask() & (1 << CharacterProfile.Phobia.NYCTOPHOBIA.ordinal()));
    }
}
