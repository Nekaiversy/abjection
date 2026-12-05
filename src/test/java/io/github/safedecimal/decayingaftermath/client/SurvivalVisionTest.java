package io.github.safedecimal.decayingaftermath.client;

import io.github.safedecimal.decayingaftermath.medical.BodyModel;
import io.github.safedecimal.decayingaftermath.medical.BodySnapshot;
import io.github.safedecimal.decayingaftermath.medical.DepressionType;
import io.github.safedecimal.decayingaftermath.medical.SurvivalSnapshot;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class SurvivalVisionTest {
    @Test void heatKeepsItsExistingPresetsAndExhaustionBeginsGently() {
        assertTarget(2f, 0f, 0f, target(37f, 1f, 1f, 300));
        assertTarget(4f, 1f, 0f, target(38.5f, 1f, 1f, 300));
        var gentlyTired = target(37f, .40f, 1f, 300);
        assertTrue(gentlyTired.pixelSize() > 2f && gentlyTired.pixelSize() < 2.2f);
        assertTrue(gentlyTired.pixelAmount() > 0f && gentlyTired.pixelAmount() < .05f);
        assertTarget(9f, 1f, 0f, target(42f, .10f, 1f, 300));
    }

    @Test void energyCrossesPixelAndHeavyThresholdsWithoutDiscreteStrengthJumps() {
        assertEquals(0f, target(37f, .45f, 1f, 300).pixelAmount());
        float previousSize = 2f, previousAmount = 0f;
        for (int index = 449; index >= 0; index--) {
            var current = target(37f, index / 1000f, 1f, 300);
            assertTrue(current.pixelSize() >= previousSize);
            assertTrue(current.pixelAmount() >= previousAmount);
            assertTrue(current.pixelSize() - previousSize < .1f);
            assertTrue(current.pixelAmount() - previousAmount < .02f);
            previousSize = current.pixelSize(); previousAmount = current.pixelAmount();
        }
        assertEquals(9f, previousSize);
        assertEquals(1f, previousAmount);
        assertTrue(target(37f, .12f, 1f, 300).pixelSize() < 4f);
    }

    @Test void ordinaryOxygenAndAirLossScaleContinuouslyAndReserveNinePixelsForCriticalLoss() {
        var healthy = target(37f, 1f, 1f, 300);
        var reducedOxygen = target(37f, 1f, .5f, 300);
        var lowAir = target(37f, 1f, 1f, 120);
        var criticalAir = target(37f, 1f, 1f, 6);
        var emptyAir = target(37f, 1f, 1f, 0);
        var criticalOxygen = target(37f, 1f, .01f, 300);
        var noOxygen = target(37f, 1f, 0f, 300);

        assertEquals(2f, healthy.pixelSize());
        assertTrue(reducedOxygen.pixelSize() > healthy.pixelSize());
        assertTrue(reducedOxygen.pixelSize() < 4f);
        assertTrue(reducedOxygen.blurRadius() > 0f);
        assertTrue(lowAir.pixelSize() > healthy.pixelSize());
        assertTrue(lowAir.pixelSize() < 4f);
        assertTrue(criticalAir.pixelSize() < 9f);
        assertEquals(9f, emptyAir.pixelSize());
        assertTrue(criticalOxygen.pixelSize() > 4f);
        assertTrue(criticalOxygen.pixelSize() < 9f);
        assertEquals(9f, noOxygen.pixelSize());
    }

    @Test void firstMediumBreathImpairmentKeepsTheNativePostEffectActive() {
        for (var target : List.of(target(37f, .449f, 1f, 300), target(37f, 1f, .639f, 300))) {
            var state = new SurvivalVisionState();
            state.setTarget(target.pixelSize(), target.pixelAmount(), target.blurRadius());
            state.advance(.05f);
            assertTrue(state.current().pixelAmount() > 0f);
            assertTrue(state.active(), "The first medium breath must have its corresponding visual effect");
            state.clearTarget();
            for (int frame = 0; frame < 120; frame++) state.advance(1f / 60f);
            assertFalse(state.active());
        }
    }

    @Test void blackAirVignetteBeginsBelowTenPercentAndReachesBlackAtEmptyAir() {
        assertEquals(0f, target(37f, 1f, 1f, 300).vignette());
        assertEquals(0f, target(37f, 1f, 1f, 30).vignette());
        assertEquals(.5f, target(37f, 1f, 1f, 15).vignette(), .00001f);
        assertEquals(1f, target(37f, 1f, 1f, 0).vignette());
        assertEquals(1f, target(37f, 1f, 1f, -20).vignette());
        assertEquals(.5f, target(37f, 1f, .05f, 300).vignette(), .00001f);
        float previous = 0;
        for (int air = 30; air >= 0; air--) {
            float current = target(37f, 1f, 1f, air).vignette();
            assertTrue(current >= previous);
            assertTrue(current - previous < .051f, "The final air bubble must not switch darkness in one step");
            previous = current;
        }
    }

    @Test void vignetteAloneFadesWithFrameTimeAndKeepsThePostPassUntilRecovered() {
        var regular = new SurvivalVisionState();
        var slowFrames = new SurvivalVisionState();
        regular.setTarget(2, 0, 0, 1);
        slowFrames.setTarget(2, 0, 0, 1);
        assertTrue(regular.active());
        regular.advance(1f / 60f);
        assertTrue(regular.current().vignette() > 0 && regular.current().vignette() < 1);
        for (int frame = 1; frame < 30; frame++) regular.advance(1f / 60f);
        for (int frame = 0; frame < 5; frame++) slowFrames.advance(.1f);
        assertEquals(regular.current().vignette(), slowFrames.current().vignette(), .0001f);
        float dark = regular.current().vignette();
        regular.clearTarget();
        regular.advance(.01f);
        assertTrue(regular.current().vignette() < dark && regular.current().vignette() > 0);
        assertTrue(regular.active());
        for (int frame = 0; frame < 240; frame++) regular.advance(1f / 60f);
        assertEquals(0, regular.current().vignette());
        assertFalse(regular.active());
    }

    @Test void depressionPresetsRemainIndependentAndStackable() {
        var seasonal = body(37f, 1f, 1f, DepressionType.SEASONAL, BodySnapshot.Mode.CONSCIOUS);
        var deep = body(37f, 1f, 1f, DepressionType.NONE, BodySnapshot.Mode.CONSCIOUS);
        var hidden = body(42f, .2f, .1f, DepressionType.SEASONAL, BodySnapshot.Mode.UNCONSCIOUS);
        var effects = new ArrayList<Identifier>();

        SurvivalVision.appendMood(effects, seasonal);
        assertEquals(List.of(SurvivalVision.DEPRESSION), effects);
        effects.clear();
        SurvivalVision.appendMood(effects, deep);
        assertTrue(effects.isEmpty());
        effects.clear();
        assertEquals(new SurvivalVision.VisionTarget(2f, 0f, 0f), SurvivalVision.target(hidden, 0, 300));
    }

    @Test void airLossDoesNotCancelAnExistingStrongHeatOrExhaustionEffect() {
        assertEquals(9f, target(42f, 1f, 1f, 120).pixelSize());
        assertEquals(9f, target(37f, 0f, .3f, 300).pixelSize());
    }

    @Test void pixelAndBlurValuesEaseInAndRestoreWithoutSnapping() {
        var state = new SurvivalVisionState();
        state.setTarget(9f, 1f, 7f);
        state.advance(.05f);
        var entering = state.current();
        assertTrue(entering.pixelSize() > 2f && entering.pixelSize() < 9f);
        assertTrue(entering.pixelAmount() > 0f && entering.pixelAmount() < 1f);
        assertTrue(entering.blurRadius() > 0f && entering.blurRadius() < 7f);

        state.clearTarget();
        state.advance(.01f);
        var restoring = state.current();
        assertTrue(restoring.pixelAmount() < entering.pixelAmount());
        assertTrue(restoring.blurRadius() < entering.blurRadius());
        assertTrue(restoring.pixelSize() < entering.pixelSize());
        assertTrue(state.active());
    }

    @Test void breathPhaseIsClampedAndClearReturnsToNeutral() {
        SurvivalVision.clearBreath();
        assertEquals(-1f, SurvivalVision.breathPhase());
        SurvivalVision.setBreathPhase(1.5f);
        assertEquals(1f, SurvivalVision.breathPhase());
        SurvivalVision.setBreathPhase(Float.NaN);
        assertEquals(-1f, SurvivalVision.breathPhase());
    }

    private static SurvivalVision.VisionTarget target(float temperature, float energy, float oxygen, int air) {
        return SurvivalVision.target(body(temperature, energy, oxygen, DepressionType.NONE, BodySnapshot.Mode.CONSCIOUS), air, 300);
    }

    private static void assertTarget(float pixelSize, float pixelAmount, float blurRadius, SurvivalVision.VisionTarget target) {
        assertEquals(pixelSize, target.pixelSize(), .0001f);
        assertEquals(pixelAmount, target.pixelAmount(), .0001f);
        assertEquals(blurRadius, target.blurRadius(), .0001f);
    }

    private static BodySnapshot body(float temperature, float energy, float oxygen, DepressionType depression,
            BodySnapshot.Mode mode) {
        var survival = new SurvivalSnapshot(1, 1, temperature, 0, 0, 1, 1, 0, 0, 0, 0, 0, 1, 0, 0,
                75, 0, 0, 1, depression, 0, 0, 0, 0);
        return new BodySnapshot(1, 1, oxygen, 0, 0, 72, mode, 0, energy, 1,
                new BodyModel().snapshot().parts(), survival);
    }
}
