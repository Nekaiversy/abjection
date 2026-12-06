package io.github.safedecimal.decayingaftermath.medical;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class InjuryVoiceStateTest {
    private static BodySnapshot body(BodySnapshot.Mode mode) {
        return new BodySnapshot(1, 1, 1, 0, 0, 72, mode, 1, 1, 1, new BodyModel().snapshot().parts());
    }
    private static final BodySnapshot HEALTHY = body(BodySnapshot.Mode.CONSCIOUS);
    private static BodySnapshot pain(float pain) {
        return new BodySnapshot(1, 1, 1, pain, 0, 72, BodySnapshot.Mode.CONSCIOUS,
                1, 1, 1, new BodyModel().snapshot().parts());
    }

    @Test void suddenPainAtSixtyPercentTriggersWhilePlayerIsStillConscious() {
        var state = new InjuryVoiceState();
        assertEquals(InjuryVoiceState.Cue.INCAPACITATED_PAIN,
                state.damage(0, pain(.4f), pain(.6f), 4, false, false, false, true, 1));
        assertEquals(InjuryVoiceState.Cue.INCAPACITATED_PAIN,
                state.damage(1, pain(.6f), pain(.8f), 4, false, false, false, true, 1));
        assertEquals(InjuryVoiceState.Cue.INCAPACITATED_PAIN,
                state.damage(2, pain(.3f), pain(.6f), 3, true, false, false, false, 1));
        // Strong fire keeps its higher-priority burning scream even when pain also spikes.
        assertEquals(InjuryVoiceState.Cue.BURN_DEATH,
                state.damage(3, pain(.3f), pain(.6f), 4, true, false, false, false, 1));
    }

    @Test void highChronicPainAndSubthresholdJumpsDoNotTriggerLongIncapacitation() {
        var state = new InjuryVoiceState();
        assertNull(state.damage(0, pain(.599f), pain(.6f), 1, false, false, false, true, 1));
        assertNull(state.damage(1, pain(.41f), pain(.6f), 1, false, false, false, true, 1));
        assertNull(state.damage(2, pain(0), pain(.599f), 1, false, false, false, true, 1));
        assertNull(state.damage(3, pain(.8f), pain(.8f), 1, false, false, false, true, 1));
        assertNull(state.damage(4, pain(.2f), pain(.8f), 0, false, false, false, true, 1));
    }

    @Test void effectivePainUsesMultipleLimbsAndNotTheMostPainfulLimbAlone() {
        var model = new BodyModel();
        var before = model.snapshot();
        model.adminSetPart(BodyPart.LEFT_ARM, "pain", 1);
        assertEquals(7f / 12f, model.snapshot().pain(), .00001f);
        var state = new InjuryVoiceState();
        assertNull(state.damage(0, before, model.snapshot(), 1, false, false, false, false, 1));
        model.adminSetPart(BodyPart.RIGHT_ARM, "pain", .3f);
        assertTrue(model.snapshot().pain() >= .6f);
        assertEquals(InjuryVoiceState.Cue.INCAPACITATED_PAIN,
                state.damage(0, before, model.snapshot(), 1, false, false, false, false, 1));
    }

    @Test void strongBurnRepeatsWholeClipsWithoutFurtherDamageAndWithoutOverlap() {
        var state = new InjuryVoiceState();
        state.burning(true);
        state.request(InjuryVoiceState.Cue.BURN_DEATH, 0);
        assertEquals(InjuryVoiceState.Cue.BURN_DEATH, state.ready(0));
        state.played(0, 104, InjuryVoiceState.Cue.BURN_DEATH);
        for (int tick = 1; tick < 106; tick++) {
            state.burning(true);
            assertNull(state.ready(tick));
            assertFalse(state.canBreathe(tick));
        }
        assertEquals(InjuryVoiceState.Cue.BURN_DEATH, state.ready(106));
        state.played(106, 160, InjuryVoiceState.Cue.BURN_DEATH);
        assertNull(state.ready(267));
        assertEquals(InjuryVoiceState.Cue.BURN_DEATH, state.ready(268));
    }

    @Test void extinguishingStopsFutureBurnClipsButKeepsTheCurrentFullClipReserved() {
        var state = new InjuryVoiceState();
        state.burning(true);
        state.request(InjuryVoiceState.Cue.BURN_DEATH, 0);
        assertEquals(InjuryVoiceState.Cue.BURN_DEATH, state.ready(0));
        state.played(0, 160, InjuryVoiceState.Cue.BURN_DEATH);
        state.burning(false);
        assertNull(state.ready(161));
        assertFalse(state.canBreathe(161));
        assertNull(state.ready(162));
        assertTrue(state.canBreathe(162));
        // Reigniting weakly must not inherit the preceding strong-fire loop.
        state.burning(true);
        assertNull(state.ready(163));
        assertTrue(state.canBreathe(163));
    }

    @Test void extinguishingCancelsBurnDeathWaitingBehindAnotherVoice() {
        var state = new InjuryVoiceState();
        state.played(0, 666, InjuryVoiceState.Cue.INCAPACITATED_PAIN);
        state.burning(true);
        state.request(InjuryVoiceState.Cue.BURN_DEATH, 1);
        state.burning(false);
        assertNull(state.ready(668));
        assertTrue(state.canBreathe(668));
    }

    @Test void weakBurnPainNeverArmsTheContinuousStrongBurnLoop() {
        var state = new InjuryVoiceState();
        state.burning(true);
        state.request(InjuryVoiceState.Cue.BURN_PAIN, 0);
        assertEquals(InjuryVoiceState.Cue.BURN_PAIN, state.ready(0));
        state.played(0, 20, InjuryVoiceState.Cue.BURN_PAIN);
        assertNull(state.ready(22));
        assertTrue(state.canBreathe(22));
    }

    @Test void extinguishingStartsAFreshDirectFireExposureForTheNextIgnition() {
        var state = new InjuryVoiceState();
        state.burning(true);
        for (int tick = 0; tick < 5; tick++)
            assertNull(state.damage(tick, HEALTHY, HEALTHY, 1, true, false, true, false, 1));
        state.burning(false);
        state.burning(true);
        // The sixth point across two separate ignitions must not satisfy the strong-fire threshold.
        assertNull(state.damage(6, HEALTHY, HEALTHY, 1, true, false, true, false, 1));
        for (int tick = 7; tick < 11; tick++)
            assertNull(state.damage(tick, HEALTHY, HEALTHY, 1, true, false, true, false, 1));
        assertEquals(InjuryVoiceState.Cue.BURN_DEATH,
                state.damage(11, HEALTHY, HEALTHY, 1, true, false, true, false, 1));
    }

    @Test void healingResetDisarmsTheStrongBurnLoopUntilANewSevereBurn() {
        var state = new InjuryVoiceState();
        state.burning(true);
        state.request(InjuryVoiceState.Cue.BURN_DEATH, 0);
        state.ready(0);
        state.played(0, 160, InjuryVoiceState.Cue.BURN_DEATH);
        state.reset();
        state.burning(true);
        assertNull(state.ready(162));
        assertTrue(state.canBreathe(162));
    }

    @Test void losingConsciousnessOrBecomingCriticalNeverTriggersIncapacitatedPain() {
        var state = new InjuryVoiceState();
        for (var mode : new BodySnapshot.Mode[]{BodySnapshot.Mode.UNCONSCIOUS,
                BodySnapshot.Mode.LAST_STANDING, BodySnapshot.Mode.DYING}) {
            assertNull(state.damage(0, HEALTHY, body(mode), 1, false, false, false, true, 1));
            assertNull(state.damage(0, HEALTHY, body(mode), 20, true, true, true, true, 0));
        }
        assertNull(state.damage(0, HEALTHY, body(BodySnapshot.Mode.UNCONSCIOUS),
                0, false, false, false, true, 0));
        assertEquals(InjuryVoiceState.Cue.TRAUMA,
                state.damage(0, HEALTHY, HEALTHY, 8, false, false, false, true, 1));
        var lowCondition = new BodySnapshot(.1f, .1f, .1f, .1f, 0, 72, BodySnapshot.Mode.CONSCIOUS,
                1, 1, 1, HEALTHY.parts());
        assertNull(state.damage(0, HEALTHY, lowCondition, 1, false, false, false, false, 1));
    }

    @Test void preexistingCriticalStateDoesNotReplayLongIncapacitationFromSmallHits() {
        var state = new InjuryVoiceState();
        var critical = body(BodySnapshot.Mode.UNCONSCIOUS);
        assertNull(state.damage(0, critical, critical, 1, false, false, false, true, 0));
        assertNull(state.damage(0, body(BodySnapshot.Mode.DEAD), critical,
                8, false, false, false, true, 0));
    }

    @Test void weakFireRollIsExactlyFifteenPercentAndNeverEscalatesFromTrailingBurnTicks() {
        var state = new InjuryVoiceState();
        assertEquals(InjuryVoiceState.Cue.BURN_PAIN,
                state.damage(0, HEALTHY, HEALTHY, 1, true, false, false, false, .149999f));
        assertNull(state.damage(20, HEALTHY, HEALTHY, 1, true, false, false, false, .15f));
        for (int tick = 40; tick < 2000; tick += 20)
            assertNull(state.damage(tick, HEALTHY, HEALTHY, 1, true, false, false, false, 1));
    }

    @Test void lavaAndStrongFireQualifyButCollapsedPlayersCannotScream() {
        var state = new InjuryVoiceState();
        assertEquals(InjuryVoiceState.Cue.BURN_DEATH,
                state.damage(0, HEALTHY, HEALTHY, .1f, true, true, false, false, 1));
        assertEquals(InjuryVoiceState.Cue.BURN_DEATH,
                state.damage(0, HEALTHY, HEALTHY, 4, true, false, false, false, 1));
        assertNull(state.damage(0, HEALTHY, body(BodySnapshot.Mode.DYING), 1, true, false, false, false, 1));
    }

    @Test void directFireEscalationUsesABoundedExposureWindow() {
        var state = new InjuryVoiceState();
        assertNull(state.damage(0, HEALTHY, HEALTHY, 2, true, false, true, false, 1));
        assertNull(state.damage(40, HEALTHY, HEALTHY, 2, true, false, true, false, 1));
        // Damage from a previous window must not turn a new mild exposure into a scream.
        assertNull(state.damage(81, HEALTHY, HEALTHY, 2, true, false, true, false, 1));
        assertNull(state.damage(82, HEALTHY, HEALTHY, 2, true, false, true, false, 1));
        assertEquals(InjuryVoiceState.Cue.BURN_DEATH,
                state.damage(83, HEALTHY, HEALTHY, 2, true, false, true, false, 1));
    }

    @Test void trailingTicksBetweenDirectFlamesDoNotEraseTheDirectExposureWindow() {
        var state = new InjuryVoiceState();
        for (int tick = 0; tick < 5; tick++) {
            assertNull(state.damage(tick * 10, HEALTHY, HEALTHY, 1, true, false, true, false, 1));
            assertNull(state.damage(tick * 10 + 1, HEALTHY, HEALTHY, 1, true, false, false, false, 1));
        }
        assertEquals(InjuryVoiceState.Cue.BURN_DEATH,
                state.damage(50, HEALTHY, HEALTHY, 1, true, false, true, false, 1));
    }

    @Test void healingResetCannotOverlapAnAlreadyBroadcastLongClip() {
        var state = new InjuryVoiceState();
        state.played(0, 666, InjuryVoiceState.Cue.INCAPACITATED_PAIN);
        state.request(InjuryVoiceState.Cue.BURN_DEATH, 1);
        state.reset();
        assertFalse(state.canBreathe(667));
        assertNull(state.ready(668));
        assertTrue(state.canBreathe(668));
    }

    @Test void injuryWaitsForBreathTailAndHighestPendingPriorityWins() {
        var state = new InjuryVoiceState();
        state.played(100, 12, null);
        state.request(InjuryVoiceState.Cue.BURN_PAIN, 101);
        state.request(InjuryVoiceState.Cue.INCAPACITATED_PAIN, 102);
        state.request(InjuryVoiceState.Cue.BURN_PAIN, 103);
        assertFalse(state.canBreathe(113));
        assertNull(state.ready(113));
        assertEquals(InjuryVoiceState.Cue.INCAPACITATED_PAIN, state.ready(114));
    }

    @Test void longInjuryClipsKeepTheirFullDurationAndRepeatedDamageDoesNotQueueCopies() {
        var state = new InjuryVoiceState();
        state.played(0, 666, InjuryVoiceState.Cue.INCAPACITATED_PAIN);
        for (int tick = 1; tick < 668; tick++) {
            state.request(InjuryVoiceState.Cue.INCAPACITATED_PAIN, tick);
            assertNull(state.ready(tick));
            assertFalse(state.canBreathe(tick));
        }
        assertNull(state.ready(668));
        assertTrue(state.canBreathe(668));
    }

    @Test void staleReactionsExpireAndAmputationUsesTheSameVoiceLane() {
        var state = new InjuryVoiceState();
        state.played(0, 200, InjuryVoiceState.Cue.TRAUMA);
        state.request(InjuryVoiceState.Cue.BURN_PAIN, 1);
        assertNull(state.ready(202));
        assertTrue(state.canBreathe(202));
        state.request(InjuryVoiceState.Cue.INCAPACITATED_PAIN, 203);
        assertEquals(InjuryVoiceState.Cue.INCAPACITATED_PAIN, state.ready(203));
        state.reset();
        assertTrue(state.canBreathe(204));
    }

    @Test void catastrophicReactionWaitsForTheFullLowerPriorityTailInsteadOfExpiring() {
        var state = new InjuryVoiceState();
        state.played(0, 60, InjuryVoiceState.Cue.TRAUMA);
        state.request(InjuryVoiceState.Cue.INCAPACITATED_PAIN, 10);
        assertNull(state.ready(61));
        assertEquals(InjuryVoiceState.Cue.INCAPACITATED_PAIN, state.ready(62));
    }

    @Test void silenceCancelsTheActiveReservationAndQueuedReactionsRatherThanReplayingOnWake() {
        var state = new InjuryVoiceState();
        state.burning(true);
        state.played(0, 666, InjuryVoiceState.Cue.INCAPACITATED_PAIN);
        state.request(InjuryVoiceState.Cue.BURN_DEATH, 1);
        state.silence();
        assertTrue(state.canBreathe(2));
        assertNull(state.ready(2));
        state.burning(true);
        assertNull(state.ready(668));
    }

    @Test void amputationRequiresTheSameEffectivePainSpikeAndRespectsAnesthesia() {
        var state = new InjuryVoiceState();
        var anesthetized = new BodyModel();
        anesthetized.treat(BodyPart.LEFT_ARM, TreatmentKind.ANESTHETIC, 1);
        var before = anesthetized.snapshot();
        assertTrue(anesthetized.amputate(BodyPart.LEFT_ARM));
        assertFalse(InjuryVoiceState.suddenPain(before, anesthetized.snapshot()));
        assertFalse(InjuryVoiceState.suddenPain(pain(.8f), pain(.8f)));
        assertTrue(InjuryVoiceState.suddenPain(pain(.3f), pain(.65f)));
        for (var mode : BodySnapshot.Mode.values())
            assertEquals(mode == BodySnapshot.Mode.CONSCIOUS, InjuryVoiceState.canVocalize(body(mode)), mode.name());
    }
}
