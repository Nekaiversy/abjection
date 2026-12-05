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
    @Test void heatAndEnergyKeepTheirExistingPixelPresets() {
        assertTarget(2f, 0f, 0f, target(37f, 1f, 1f, 300));
        assertTarget(4f, 1f, 0f, target(38.5f, 1f, 1f, 300));
        assertTarget(4f, 1f, 0f, target(37f, .40f, 1f, 300));
        assertTarget(9f, 1f, 0f, target(42f, .10f, 1f, 300));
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
        assertEquals(9f, target(37f, .1f, .3f, 300).pixelSize());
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
