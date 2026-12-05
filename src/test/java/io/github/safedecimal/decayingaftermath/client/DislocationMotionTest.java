package io.github.safedecimal.decayingaftermath.client;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class DislocationMotionTest {
    @Test void initialBoneUsesCuFinishPointAndTimerRadius() {
        var motion = new DislocationMotion(80, 0, 20);
        assertEquals(775, motion.bone().x(), 1e-9);
        assertEquals(54.6, motion.bone().y(), 1e-9);
        assertEquals(80, motion.remainingPercent(), 1e-9);
    }

    @Test void hitRequiresCuPainSpeedClickAndBoneContactGates() {
        var tooPainful = new DislocationMotion(80, 0, 76);
        assertFalse(tooPainful.strike(true, true, 10, 0, 1, 18));
        var motion = new DislocationMotion(80, 0, 20);
        assertFalse(motion.strike(true, false, 10, 0, 1, 18));
        assertFalse(motion.strike(false, true, 10, 0, 1, 18));
        assertFalse(motion.strike(true, true, 3.99, 0, 1, 18));
        assertTrue(motion.strike(true, true, 10, 0, 1, 18));
        assertEquals(38, motion.pain(), 1e-9);
        assertEquals(200, motion.velocity().x(), 1e-9);
        assertEquals(-2, motion.handRecoil().x(), 1e-9); // CU ForceUngrab reflects the hand at -0.2.
    }

    @Test void initialBoneUsesTheCuRightQuarterAngle() {
        var motion = new DislocationMotion(80, Math.PI / 3, 20);
        assertEquals(575, motion.bone().x(), 1e-9);
        assertEquals(54.6 + 80 * 5 * Math.sin(Math.PI / 3), motion.bone().y(), 1e-9);
        assertEquals(80, motion.remainingPercent(), 1e-9);
    }

    @Test void boneSpeedGateStopsFurtherHitsUntilVelocityFallsBelowCuLimit() {
        var motion = new DislocationMotion(80, 0, 20);
        assertTrue(motion.strike(true, true, 4, 0, .7, 15));
        assertEquals(56, motion.velocity().x(), 1e-9);
        assertTrue(motion.strike(true, true, 4, 0, .7, 15));
        assertEquals(112, motion.velocity().x(), 1e-9);
        assertFalse(motion.strike(true, true, 10, 0, 1, 18));

        motion.tick(.1);
        assertEquals(72.8, motion.velocity().x(), 1e-9);
        assertFalse(motion.strike(true, true, 10, 0, 1, 18));
        motion.tick(.1);
        assertTrue(motion.strike(true, true, 4, 0, .7, 15));
    }

    @Test void updateUsesCuVelocityAndDampingAndCompletesWithinFifteenUiUnits() {
        var motion = new DislocationMotion(80, 0, 20);
        assertTrue(motion.strike(true, true, 10, 0, 1, 18));
        motion.tick(1.0 / 60.0);
        assertEquals(786.6666666667, motion.bone().x(), 1e-8);
        assertEquals(188.3333333333, motion.velocity().x(), 1e-8);

        var close = new DislocationMotion(2, 0, 20);
        close.tick(1.0 / 60.0);
        assertTrue(close.complete());
    }
}
