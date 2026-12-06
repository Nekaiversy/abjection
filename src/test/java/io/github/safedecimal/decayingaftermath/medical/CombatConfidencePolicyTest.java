package io.github.safedecimal.decayingaftermath.medical;

import java.util.Set;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class CombatConfidencePolicyTest {
    private static BodySnapshot body(float condition, float blood, float oxygen, float pain,
            float energy, float consciousness, BodySnapshot.Mode mode) {
        return new BodySnapshot(condition, blood, oxygen, pain, 0, 75, mode, 0, energy, consciousness,
                new BodyModel().snapshot().parts(), SurvivalSnapshot.legacy(blood));
    }

    private static BodySnapshot healthy() {
        return body(1, 1, 1, 0, 1, 1, BodySnapshot.Mode.CONSCIOUS);
    }

    @Test void painLossOfBloodOxygenConsciousnessAndEnergyAllSlowLearning() {
        assertEquals(0, CombatConfidencePolicy.suffering(healthy()));
        for (var strained : new BodySnapshot[] {
                body(.5f, 1, 1, 0, 1, 1, BodySnapshot.Mode.CONSCIOUS),
                body(1, .5f, 1, 0, 1, 1, BodySnapshot.Mode.CONSCIOUS),
                body(1, 1, .6f, 0, 1, 1, BodySnapshot.Mode.CONSCIOUS),
                body(1, 1, 1, .8f, 1, 1, BodySnapshot.Mode.CONSCIOUS),
                body(1, 1, 1, 0, .4f, 1, BodySnapshot.Mode.CONSCIOUS),
                body(1, 1, 1, 0, 1, .5f, BodySnapshot.Mode.CONSCIOUS)}) {
            float suffering = CombatConfidencePolicy.suffering(strained);
            assertTrue(suffering > .5f);
            assertTrue(CombatConfidencePolicy.confidenceGain(.3f, suffering, null)
                    < CombatConfidencePolicy.confidenceGain(.3f, 0, null) / 3);
        }
    }

    @Test void localizedInjuryCountsEvenWhenGlobalConditionAndPainAppearHealthy() {
        var healthy = healthy();
        for (var injury : new BodySnapshot.PartSnapshot[] {
                new BodySnapshot.PartSnapshot(1, .15f, 0, false, false, false, false),
                new BodySnapshot.PartSnapshot(1, 0, 0, true, false, false, false),
                new BodySnapshot.PartSnapshot(.1f, 0, 0, false, false, false, false)}) {
            var parts = healthy.parts();
            parts[BodyPart.LEFT_ARM.ordinal()] = injury;
            assertTrue(CombatConfidencePolicy.suffering(healthy.withParts(parts)) >= .6f);
        }
    }

    @Test void desperateSurvivalStatesHaveTheSlowestButStillPositiveProgress() {
        float safe = CombatConfidencePolicy.confidenceGain(.4f, 0, null);
        for (var mode : new BodySnapshot.Mode[] {BodySnapshot.Mode.LAST_STANDING,
                BodySnapshot.Mode.DYING, BodySnapshot.Mode.UNCONSCIOUS, BodySnapshot.Mode.DEAD}) {
            assertEquals(1, CombatConfidencePolicy.suffering(body(1, 1, 1, 0, 1, 1, mode)));
        }
        assertEquals(1, CombatConfidencePolicy.suffering(healthy().withCardiacTicks(-20)));
        float desperate = CombatConfidencePolicy.confidenceGain(.4f, 1, null);
        assertTrue(desperate > 0);
        assertEquals(safe / 50, desperate, .0000001f);
    }

    @Test void successfulLearningBuildsGraduallyAndVictoriesNeverHaveOneFixedValue() {
        float initial = CombatConfidencePolicy.confidenceGain(0, 0, null);
        float experienced = CombatConfidencePolicy.confidenceGain(.8f, 0, null);
        assertTrue(experienced > initial);
        assertTrue(initial < .004f);
        float confidence = 0;
        int safeVictories = 0;
        while (confidence < 1 && safeVictories < 1000) {
            confidence += CombatConfidencePolicy.confidenceGain(confidence, 0, null);
            safeVictories++;
        }
        assertTrue(safeVictories > 150 && safeVictories < 400);
        float desperateConfidence = 0;
        for (int kill = 0; kill < safeVictories; kill++)
            desperateConfidence += CombatConfidencePolicy.confidenceGain(desperateConfidence, 1, null);
        assertTrue(desperateConfidence > 0 && desperateConfidence < .03f);
    }

    @Test void personalityChangesLearningSpeedWithoutReversingSufferingPenalty() {
        float slowestSafe = Float.POSITIVE_INFINITY;
        float fastestDesperate = 0;
        for (var trait : CharacterProfile.PersonalityTrait.values()) {
            var profile = new CharacterProfile(trait, Set.of(), Set.of(), Set.of());
            float safe = CombatConfidencePolicy.confidenceGain(.5f, 0, profile);
            float desperate = CombatConfidencePolicy.confidenceGain(.5f, 1, profile);
            assertTrue(safe > desperate);
            slowestSafe = Math.min(slowestSafe, safe);
            fastestDesperate = Math.max(fastestDesperate, desperate);
        }
        assertTrue(slowestSafe > fastestDesperate * 20);
    }
}
