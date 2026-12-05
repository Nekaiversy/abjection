package io.github.safedecimal.decayingaftermath.medical;

import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;

final class CoopCprTest {
    private static BodyModel arrested() {
        var body=new BodyModel();
        body.damage(BodyPart.LEFT_ARM,2,DamageKind.CUT);
        body.treat(BodyPart.TORSO,TreatmentKind.COMBAT_STIMULANT,1);
        body.treat(BodyPart.TORSO,TreatmentKind.COMBAT_STIMULANT,1);
        for(int i=0;i<CardiacRhythm.COLLAPSE;i++)body.tick(false,false);
        assertTrue(body.snapshot().cardiacArrest());return body;
    }
    @Test void healthyAndDeadPatientsCannotReceiveCompressions() {
        var body=new BodyModel();var before=body.snapshot();
        assertFalse(body.cprCompression());assertEquals(before.cardiacTicks(),body.snapshot().cardiacTicks());
        assertEquals(before.oxygen(),body.snapshot().oxygen());assertEquals(before.brainHealth(),body.snapshot().brainHealth());
        assertEquals(before.energy(),body.snapshot().energy());
        body.kill();assertFalse(body.cprCompression());assertEquals(BodySnapshot.Mode.DEAD,body.mode());
    }
    @Test void compressionsPreserveRhythmAndNeverHealTissueBloodOrBrain() {
        var body=arrested();var before=body.snapshot();
        assertTrue(body.cprCompression());var after=body.snapshot();
        assertEquals(before.cardiacTicks(),after.cardiacTicks());assertEquals(0f,after.bpm());
        assertEquals(before.blood(),after.blood());assertEquals(before.brainHealth(),after.brainHealth());
        for(BodyPart part:BodyPart.values())assertEquals(before.part(part),after.part(part));
        assertTrue(after.oxygen()>=before.oxygen(),"CPR must not lower high oxygen reserves");
        assertEquals(BodySnapshot.Mode.UNCONSCIOUS,after.mode());
    }
    @Test void compressionsBuyAWindowOnlyWhileTheHelperKeepsWorking() {
        var supported=arrested();var unsupported=BodyModel.restoreState(supported.saveState());
        int initial=supported.snapshot().cardiacTicks();supported.cprCompression();
        for(int i=0;i<10;i++){supported.tick(false,false);unsupported.tick(false,false);}
        assertEquals(initial,supported.snapshot().cardiacTicks());
        assertEquals(initial+10,unsupported.snapshot().cardiacTicks());
        assertTrue(supported.snapshot().oxygen()>unsupported.snapshot().oxygen());
        for(int i=0;i<4;i++)supported.tick(false,false);
        assertTrue(supported.snapshot().cardiacTicks()>initial,"The rescue timer must resume when compressions stop");
        assertTrue(supported.snapshot().cardiacArrest());
    }
    @Test void savedPatientsDoNotKeepAStaleHelperSupportEffect() {
        var body=arrested();body.cprCompression();
        var loaded=BodyModel.restoreState(body.saveState());int initial=loaded.snapshot().cardiacTicks();
        loaded.tick(false,false);assertEquals(initial+1,loaded.snapshot().cardiacTicks());
    }
    @Test void successfulShockCannotLeavePhantomCompressionsForAnotherArrest() {
        for(boolean legacy:new boolean[]{false,true}) {
            var body=BodyModel.restore(new BodyModel().snapshot().withCardiacTicks(-600));
            assertTrue(body.cprCompression());
            if(legacy)assertTrue(body.defibrillate());
            else assertEquals(DefibShockPolicy.Result.CONVERTED,body.defibrillate(true,0,.5f));
            assertNewArrestRunsWithoutHelper(body);
        }
    }
    @Test void recoveredPatientCannotStoreCompressionsAcrossLongHealthyPeriod() {
        var body=BodyModel.restore(new BodyModel().snapshot().withCardiacTicks(-600));
        assertTrue(body.cprCompression());
        assertEquals(DefibShockPolicy.Result.CONVERTED,body.defibrillate(true,0,.5f));
        for(int i=0;i<300;i++)body.tick(false,false);
        assertEquals(0,body.snapshot().cardiacTicks());
        assertNewArrestRunsWithoutHelper(body);
    }
    private static void assertNewArrestRunsWithoutHelper(BodyModel body) {
        assertEquals(DefibShockPolicy.Result.ARREST,body.defibrillate(false,200,0));
        int initial=body.snapshot().cardiacTicks();
        body.tick(false,false);
        assertEquals(initial+1,body.snapshot().cardiacTicks(),"A new arrest must not inherit an old helper's CPR window");
    }
}
