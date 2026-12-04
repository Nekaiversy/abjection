package io.github.safedecimal.decayingaftermath.medical;

import java.util.Set;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class CombatMoraleTest {
    private static final CharacterProfile FEARFUL = new CharacterProfile(
            CharacterProfile.PersonalityTrait.PRAGMATIC,
            Set.of(CharacterProfile.Phobia.NYCTOPHOBIA, CharacterProfile.Phobia.HEMOPHOBIA), Set.of(), Set.of());
    private static final BodyEnvironment DARK = new BodyEnvironment(20, .25f, false, true,
            false, false, false, 0, 48, true, true, 1, false, false, false, false, 0, 0, 0, true);

    @Test void victoryGivesSmallTemporaryConfidenceWithoutReducingAnyDepressionBurden() {
        for (DepressionType type : DepressionType.values()) {
            MentalHealthModel control = new MentalHealthModel();
            control.adminSetMood(-.1f);
            control.adminSetDepression(type);
            MentalHealthModel victor = control.copyMemory();
            float before = victor.moodReserve();
            assertFalse(victor.noteMonsterKill(false, CharacterProfile.DEFAULT));
            assertTrue(victor.moodReserve() > before);
            assertTrue(victor.moodReserve() - before <= .026f);
            assertEquals(type, victor.depression());
            for (int kill = 0; kill < 200; kill++) victor.noteMonsterKill(false, CharacterProfile.DEFAULT);
            assertTrue(victor.combatMoraleBonus() <= MentalHealthModel.MAX_COMBAT_MORALE);
            assertEquals(control.chronicBurden(), victor.chronicBurden());
            assertEquals(control.lightDeficit(), victor.lightDeficit());
            assertEquals(control.situationalStress(), victor.situationalStress());
            assertEquals(control.psychosisLoad(), victor.psychosisLoad());
            assertEquals(control.therapyProgress(), victor.therapyProgress());
            assertEquals(control.ptsdLoad(), victor.ptsdLoad());
            // Includes ticks after the kill: retaining the enum in the handler alone is insufficient.
            for (int tick = 0; tick < 700; tick++) {
                control.tick(DARK, 0, 0, 0, 1, 0, 37, 0, true);
                victor.tick(DARK, 0, 0, 0, 1, 0, 37, 0, true);
                assertEquals(control.depression(), victor.depression(), type.toString());
                assertEquals(control.chronicBurden(), victor.chronicBurden());
            }
            assertEquals(0f, victor.combatMoraleBonus());
            assertEquals(control.moodReserve(), victor.moodReserve());
        }
    }

    @Test void thirtyDarkNightKillsRemoveInnateFearButPreserveUnrelatedPhobias() {
        MentalHealthModel mental = new MentalHealthModel();
        for (int kill = 0; kill < 100; kill++) assertFalse(mental.noteMonsterKill(false, FEARFUL));
        assertEquals(0, mental.nightMonsterKills());
        for (int kill = 0; kill < 29; kill++) assertFalse(mental.noteMonsterKill(true, FEARFUL));
        assertFalse(mental.nyctophobiaOvercome());
        assertTrue(mental.noteMonsterKill(true, FEARFUL));
        assertTrue(mental.nyctophobiaOvercome());
        CharacterProfile effective = FEARFUL.withAcquired(mental.acquiredPhobiasMask(),
                mental.acquiredDislikesMask(), mental.nyctophobiaOvercome());
        assertFalse(effective.hasPhobia(CharacterProfile.Phobia.NYCTOPHOBIA));
        assertTrue(effective.hasPhobia(CharacterProfile.Phobia.HEMOPHOBIA));
        assertTrue(FEARFUL.hasPhobia(CharacterProfile.Phobia.NYCTOPHOBIA));
        assertFalse(mental.noteMonsterKill(true, FEARFUL), "Recovery notice is only emitted once");
        assertEquals(30, mental.nightMonsterKills());
    }

    @Test void acquiredFearAlsoDisappearsAndDarknessPenaltyStopsUsingIt() {
        int fearBit = 1 << CharacterProfile.Phobia.NYCTOPHOBIA.ordinal();
        MentalHealthModel fearful = new MentalHealthModel(.1f, 0, 0, 0, 0, 0, 0, 0,
                DepressionType.NONE, 0, 0, 0, 0, 0, fearBit, 0);
        MentalHealthModel experienced = fearful.copyMemory();
        for (int kill = 0; kill < 29; kill++) experienced.noteMonsterKill(true, CharacterProfile.DEFAULT);
        assertTrue(experienced.noteMonsterKill(true, CharacterProfile.DEFAULT));
        assertEquals(0, experienced.acquiredPhobiasMask() & fearBit);
        experienced.restoreCombatMorale(0);
        for (int tick = 0; tick < 200; tick++) {
            fearful.tick(DARK, 0, 0, 0, 1, 0, 37, 0, true);
            experienced.tick(DARK, 0, 0, 0, 1, 0, 37, 0, true);
        }
        assertTrue(experienced.moodReserve() > fearful.moodReserve());
        assertEquals(0, experienced.activeFactors() & MoodFactors.PHOBIA);
        assertNotEquals(0, fearful.activeFactors() & MoodFactors.PHOBIA);
        assertNull(experienced.evaluateTraumaComplication(DARK, CharacterProfile.DEFAULT,
                .5f, false, false, false, false));
        assertEquals(0, experienced.acquiredPhobiasMask() & fearBit);
    }

    @Test void learningWithoutAPhobiaDoesNotEmitAFalseRecoveryNotice() {
        MentalHealthModel mental = new MentalHealthModel();
        for (int kill = 0; kill < 40; kill++) assertFalse(mental.noteMonsterKill(true, CharacterProfile.DEFAULT));
        assertEquals(30, mental.nightMonsterKills());
        assertTrue(mental.nyctophobiaOvercome());
    }
}
