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

    @Test void sustainedSafeVictoriesRemoveInnateFearButThirtyKillsDoNot() {
        MentalHealthModel mental = new MentalHealthModel();
        for (int kill = 0; kill < 100; kill++) assertFalse(mental.noteMonsterKill(false, FEARFUL));
        assertEquals(0, mental.nightMonsterKills());
        for (int kill = 0; kill < 30; kill++) assertFalse(mental.noteMonsterKill(true, FEARFUL));
        assertFalse(mental.nyctophobiaOvercome());
        boolean recovered = false;
        int victories = 30;
        while (!recovered && victories < 1000) {
            recovered = mental.noteMonsterKill(true, FEARFUL);
            victories++;
        }
        assertTrue(recovered);
        assertTrue(victories > 100);
        assertTrue(mental.nyctophobiaOvercome());
        CharacterProfile effective = FEARFUL.withAcquired(mental.acquiredPhobiasMask(),
                mental.acquiredDislikesMask(), mental.nyctophobiaOvercome());
        assertFalse(effective.hasPhobia(CharacterProfile.Phobia.NYCTOPHOBIA));
        assertTrue(effective.hasPhobia(CharacterProfile.Phobia.HEMOPHOBIA));
        assertTrue(FEARFUL.hasPhobia(CharacterProfile.Phobia.NYCTOPHOBIA));
        assertFalse(mental.noteMonsterKill(true, FEARFUL), "Recovery notice is only emitted once");
        assertEquals(victories + 1, mental.nightMonsterKills());
    }

    @Test void acquiredFearAlsoDisappearsAndDarknessPenaltyStopsUsingIt() {
        int fearBit = 1 << CharacterProfile.Phobia.NYCTOPHOBIA.ordinal();
        MentalHealthModel fearful = new MentalHealthModel(.1f, 0, 0, 0, 0, 0, 0, 0,
                DepressionType.NONE, 0, 0, 0, 0, 0, fearBit, 0);
        MentalHealthModel experienced = fearful.copyMemory();
        experienced.restoreCombatExperience(200, false, .999f);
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
        for (int kill = 0; kill < 500; kill++) assertFalse(mental.noteMonsterKill(true, CharacterProfile.DEFAULT));
        assertEquals(500, mental.nightMonsterKills());
        assertTrue(mental.nyctophobiaOvercome());
    }

    @Test void survivalFightsProgressMuchMoreSlowlyThanComfortableVictories() {
        MentalHealthModel safe = new MentalHealthModel(), desperate = new MentalHealthModel();
        for (int kill = 0; kill < 150; kill++) {
            safe.noteMonsterKill(true, FEARFUL, 0);
            desperate.noteMonsterKill(true, FEARFUL, 1);
        }
        assertFalse(safe.nyctophobiaOvercome());
        assertTrue(safe.nightCombatConfidence() > .3f);
        assertTrue(desperate.nightCombatConfidence() > 0, "Survival still teaches a little");
        assertTrue(desperate.nightCombatConfidence() < safe.nightCombatConfidence() / 30);
        assertFalse(desperate.nyctophobiaOvercome());
        assertEquals(safe.nightMonsterKills(), desperate.nightMonsterKills());

        MentalHealthModel comfortable = new MentalHealthModel(), injured = new MentalHealthModel();
        comfortable.adminSetMood(0);
        injured.adminSetMood(0);
        comfortable.noteMonsterKill(false, FEARFUL, 0);
        injured.noteMonsterKill(false, FEARFUL, 1);
        assertTrue(injured.combatMoraleBonus() > 0);
        assertTrue(injured.combatMoraleBonus() < comfortable.combatMoraleBonus() / 10);
    }

    @Test void nearDeathKeepsLearningSlowEvenAfterHealingUntilRecentSufferingFades() {
        MentalHealthModel mental = new MentalHealthModel();
        mental.onNearDeath(.1f);
        mental.noteMonsterKill(true, FEARFUL, 0);
        float shakenGain = mental.nightCombatConfidence();
        assertEquals(1, mental.recentCombatSuffering());
        for (int tick = 0; tick < 1250; tick++) mental.tick(DARK, 0, 0, 0, 1, 0, 37, 0, true);
        assertEquals(0, mental.recentCombatSuffering());
        float before = mental.nightCombatConfidence();
        mental.noteMonsterKill(true, FEARFUL, 0);
        assertTrue(mental.nightCombatConfidence() - before > shakenGain * 30);
    }

    @Test void partialConfidenceWeakensDarknessPhobiaGradually() {
        MentalHealthModel fearful = new MentalHealthModel(), adapting = new MentalHealthModel();
        adapting.restoreCombatExperience(150, false, .5f);
        for (int tick = 0; tick < 100; tick++) {
            fearful.tick(DARK, 0, 0, 0, 1, 0, 37, 0, true, FEARFUL, false);
            adapting.tick(DARK, 0, 0, 0, 1, 0, 37, 0, true, FEARFUL, false);
        }
        assertFalse(adapting.nyctophobiaOvercome());
        assertTrue(adapting.moodReserve() > fearful.moodReserve());
        assertTrue(adapting.situationalStress() < fearful.situationalStress());
        assertNotEquals(0, adapting.activeFactors() & MoodFactors.PHOBIA);
    }
}
