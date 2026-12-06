package io.github.safedecimal.decayingaftermath.medical;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static io.github.safedecimal.decayingaftermath.medical.BodySnapshot.Mode.*;

class AcuteTraumaPolicyTest {
    @Test void catastrophicFallsAndHugeVitalImpactsCauseImmediateMedicalDeath() {
        for (float amount : new float[]{40, 80, 1000}) {
            var body = new BodyModel(); body.fall(amount);
            assertEquals(DEAD, body.snapshot().mode());
            assertEquals(0, body.snapshot().bpm());
        }
        for (BodyPart part : new BodyPart[]{BodyPart.HEAD, BodyPart.TORSO}) {
            var body = new BodyModel(); body.damage(part, 60, DamageKind.BLUNT);
            assertEquals(DEAD, body.snapshot().mode());
        }
        var limb = new BodyModel(); limb.damage(BodyPart.LEFT_ARM, 60, DamageKind.CUT);
        assertNotEquals(DEAD, limb.snapshot().mode(), "Destroying a limb is not automatic instant death");
        assertFalse(AcuteTraumaPolicy.catastrophicFall(Float.NaN));
        assertFalse(AcuteTraumaPolicy.catastrophicHit(BodyPart.HEAD, Float.POSITIVE_INFINITY, DamageKind.BLUNT));
    }

    @Test void aRecoverableFallRemainsOneImpactEvenWhenItDamagesSixParts() {
        var body = new BodyModel(); body.fall(32);
        assertNotEquals(DEAD, body.snapshot().mode());
        assertTrue(body.snapshot().part(BodyPart.LEFT_LEG).fractured());
        assertTrue(body.snapshot().part(BodyPart.RIGHT_LEG).fractured());
        var explosive = new BodyModel();
        explosive.acuteTrauma(() -> {
            explosive.damage(BodyPart.HEAD, 32, DamageKind.EXPLOSION);
            explosive.damage(BodyPart.LEFT_ARM, 4, DamageKind.EXPLOSION);
            explosive.damage(BodyPart.RIGHT_ARM, 4, DamageKind.EXPLOSION);
        });
        assertEquals(LAST_STANDING, explosive.snapshot().mode(), "One explosion is not three later attacks");
    }

    @Test void anotherActualHitDuringCriticalIntroOrDyingEndsTheRescueImmediately() {
        var intro = new BodyModel(); intro.damage(BodyPart.HEAD, 32, DamageKind.BLUNT);
        assertEquals(LAST_STANDING, intro.snapshot().mode());
        intro.damage(BodyPart.LEFT_ARM, 1, DamageKind.CUT);
        assertEquals(DEAD, intro.snapshot().mode());
        var dying = new BodyModel(); dying.adminSetMode(DYING);
        dying.damage(BodyPart.LEFT_ARM, 1, DamageKind.CUT);
        assertEquals(DEAD, dying.snapshot().mode());
        var zero = new BodyModel(); zero.adminSetMode(DYING);
        zero.damage(BodyPart.LEFT_ARM, 0, DamageKind.CUT);
        assertEquals(DYING, zero.snapshot().mode());
    }

    @Test void lastStandEndsLyingAndAllowsAnExplicitStandRatherThanAutoStandingWithTheHeartbeat() {
        var body = new BodyModel(); body.damage(BodyPart.HEAD, 32, DamageKind.BLUNT);
        for (int tick = 0; tick < BodyModel.LAST_STANDING_TICKS; tick++) body.tick(false, false);
        assertEquals(UNCONSCIOUS, body.snapshot().mode());
        assertTrue(body.recoveringAfterLastStand());
        assertTrue(body.tryStandUp());
        assertEquals(CONSCIOUS, body.snapshot().mode());
        assertFalse(body.recoveringAfterLastStand());
    }

    @Test void passiveCriticalPhysiologyDoesNotPretendToBeASecondExternalAttack() {
        var body = new BodyModel(); body.adminSetMode(DYING);
        body.adminSetVitals(1, .14f, 1, 1);
        body.tick(false, false);
        assertEquals(DYING, body.snapshot().mode());
        var intro = new BodyModel(); intro.damage(BodyPart.HEAD, 32, DamageKind.BLUNT);
        for (int tick = 0; tick < 20; tick++) intro.tick(false, false);
        assertEquals(LAST_STANDING, intro.snapshot().mode());
    }

    @Test void laterOrdinaryFaintDuringTheAdrenalineBoostIsNotTheOriginalLyingRecovery() {
        var body = new BodyModel(); body.damage(BodyPart.HEAD, 32, DamageKind.BLUNT);
        for (int tick = 0; tick < BodyModel.LAST_STANDING_TICKS; tick++) body.tick(false, false);
        assertTrue(body.tryStandUp());
        assertTrue(body.saveState().lastStandingBoostTicks() > 0);
        body.reduceOxygen(.75f);
        assertEquals(UNCONSCIOUS, body.mode());
        assertFalse(body.recoveringAfterLastStand());
        body.damage(BodyPart.LEFT_ARM, .1f, DamageKind.CUT);
        assertNotEquals(DEAD, body.mode(), "An ordinary later faint is not the original critical recovery");
    }

    @Test void lyingRecoveryIsSavedIndependentlyOfTheAdrenalineBoostTimer() {
        var body = new BodyModel(); body.damage(BodyPart.HEAD, 32, DamageKind.BLUNT);
        for (int tick = 0; tick < BodyModel.LAST_STANDING_TICKS; tick++) body.tick(false, false);
        var saved = body.saveState();
        assertTrue(BodyModel.restoreState(saved).recoveringAfterLastStand());
        var expiredBoost = new BodyModel.SavedState(saved.snapshot(), saved.careTicks(), saved.regenerationTicks(),
                saved.tourniquetTicks(), saved.lastStandingSpent(), saved.stableTicks(), saved.lastStandingTicks(),
                0, saved.dyingTicks(), saved.disinfectionTicks(), saved.anestheticTicks(), saved.infectionAgeTicks(),
                saved.skinHealAmount(), saved.bandageSlowAmount(), saved.rawLocalPain(), saved.wounds(),
                saved.survivalState(), saved.faintRecovered(), saved.voluntarySleeping(), saved.voluntarySleepTicks(),
                saved.discoveredChemRecipes(), saved.lobotomized(), saved.lastStandingRecovery());
        var restored = BodyModel.restoreState(expiredBoost);
        assertTrue(restored.recoveringAfterLastStand());
        assertTrue(restored.tryStandUp());
        assertFalse(restored.saveState().lastStandingRecovery());
    }

    @Test void aNewVitalCollapseAfterUsingLastStandDoesNotRestartASlowDyingCountdown() {
        var body = new BodyModel(); body.damage(BodyPart.HEAD, 32, DamageKind.BLUNT);
        for (int tick = 0; tick < BodyModel.LAST_STANDING_TICKS; tick++) body.tick(false, false);
        assertTrue(body.tryStandUp());
        body.damage(BodyPart.HEAD, 35, DamageKind.BLUNT);
        assertEquals(DEAD, body.snapshot().mode());
    }
}
