package io.github.safedecimal.decayingaftermath.client;

import io.github.safedecimal.decayingaftermath.medical.BodyModel;
import io.github.safedecimal.decayingaftermath.medical.BodySnapshot;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class SleepCirclePolicyTest {
    private static BodySnapshot body(BodySnapshot.Mode mode,float progress) {
        return new BodySnapshot(.2f,.3f,.4f,0,0,72,mode,progress,1,.2f,new BodyModel().snapshot().parts());
    }
    @Test void dyingCircleIsVisibleFromFirstPacketThroughTheEntireCountdown() {
        for(float progress:new float[]{1,.9f,.5f,.05f,0})
            assertEquals(1,MedicalPresentationPolicy.sleepCircleAlpha(body(BodySnapshot.Mode.DYING,progress),false));
    }
    @Test void unconsciousCircleDoesNotWaitForFadeOrNonzeroRecoveryProgress() {
        var b=body(BodySnapshot.Mode.UNCONSCIOUS,0);var timeline=new MedicalPresentationTimeline();
        assertEquals(0,timeline.circleAlpha());assertEquals(1,MedicalPresentationPolicy.sleepCircleAlpha(b,false));
        assertEquals(.965,MedicalPresentationPolicy.sleepBlackout(b,timeline.black(),0));
    }
    @Test void pausedRecoveryAndArrestKeepTheCompleteDimTrack() {
        var b=body(BodySnapshot.Mode.UNCONSCIOUS,0);
        assertEquals(1,MedicalPresentationPolicy.sleepCircleAlpha(b,false));
        assertEquals(1,MedicalPresentationPolicy.sleepCircleAlpha(b.withCardiacTicks(-600),false));
    }
    @Test void wakingAndDeathRemoveTheCircleImmediatelyWithoutFadeGhost() {
        assertEquals(0,MedicalPresentationPolicy.sleepCircleAlpha(body(BodySnapshot.Mode.CONSCIOUS,1),false));
        assertEquals(0,MedicalPresentationPolicy.sleepCircleAlpha(body(BodySnapshot.Mode.DEAD,0),false));
        assertEquals(0,MedicalPresentationPolicy.sleepCircleAlpha(null,false));
    }
    @Test void lastStandingIntroAndModeAreNotOverlaidBySleepCircle() {
        assertEquals(0,MedicalPresentationPolicy.sleepCircleAlpha(body(BodySnapshot.Mode.UNCONSCIOUS,0),true));
        assertEquals(0,MedicalPresentationPolicy.sleepCircleAlpha(body(BodySnapshot.Mode.LAST_STANDING,1),false));
    }
    @Test void briefGlimpsesDoNotEraseTheCircleOrTheBlackoutBackground() {
        var b=body(BodySnapshot.Mode.UNCONSCIOUS,.5f);
        assertEquals(.835,MedicalPresentationPolicy.sleepBlackout(b,0,.13),1e-9);
        assertEquals(1,MedicalPresentationPolicy.sleepCircleAlpha(b,false));
        assertEquals(.965,MedicalPresentationPolicy.sleepBlackout(b,Double.NaN,Double.NaN));
        assertEquals(.965,MedicalPresentationPolicy.sleepBlackout(b,0,-10));
    }
    @Test void dyingRemainsTreatableAndDoesNotGetTheUnconsciousWorldBlackout() {
        var b=body(BodySnapshot.Mode.DYING,.9f);
        assertEquals(.2,MedicalPresentationPolicy.sleepBlackout(b,.2,.13),1e-9);
        assertEquals(.35,MedicalPresentationPolicy.blackOverlay(b,.8,true));
    }
    @Test void indicatorFadesInAndOutWithTheLastVisibleRecoverySnapshot() {
        var recovery = new RecoveryIndicator();
        var fainted = body(BodySnapshot.Mode.UNCONSCIOUS, .6f);
        recovery.advance(fainted, false, 0);
        assertEquals(0, recovery.alpha(0));
        assertEquals(.5, recovery.alpha(.325), 1e-9);
        recovery.advance(fainted, false, .65);
        assertEquals(1, recovery.alpha(0));

        var awake = body(BodySnapshot.Mode.CONSCIOUS, 1);
        recovery.advance(awake, false, 0);
        assertSame(fainted, recovery.body());
        assertEquals(.5, recovery.alpha(.425), 1e-9);
        recovery.advance(awake, false, .85);
        assertEquals(0, recovery.alpha(0));
        assertNull(recovery.body());
    }

    @Test void deathAndLastStandingImmediatelyClearTheIndicator() {
        var recovery = new RecoveryIndicator();
        var dying = body(BodySnapshot.Mode.DYING, .2f);
        recovery.advance(dying, false, 1);
        recovery.advance(dying, true, 0);
        assertNull(recovery.body());
        recovery.advance(dying, false, 1);
        recovery.advance(body(BodySnapshot.Mode.DEAD, 0), false, 0);
        assertEquals(0, recovery.alpha(0));
    }

    @Test void recoveredPlayerDoesNotSeeAStaleFatalClockDuringTheOrdinaryFade() {
        var indicator = new RecoveryIndicator();
        for (var danger : new BodySnapshot[]{body(BodySnapshot.Mode.DYING, .01f),
                body(BodySnapshot.Mode.UNCONSCIOUS, 0).withCardiacTicks(-1)}) {
            indicator.advance(danger, false, 1);
            assertEquals(1, indicator.alpha(0));
            indicator.advance(new BodyModel().snapshot(), false, 0);
            assertNull(indicator.body());
            assertEquals(0, indicator.alpha(0));
        }
    }
}
