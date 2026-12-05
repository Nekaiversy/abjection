package io.github.safedecimal.decayingaftermath.medical;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static io.github.safedecimal.decayingaftermath.medical.BodySnapshot.Mode.*;

class RunningConsciousnessTest {
    @Test void healthyWalkingAndSprintingConsumeEnergyButNotConsciousness() {
        for(boolean sprint:new boolean[]{false,true}) {
            var body=new BodyModel();
            for(int i=0;i<6000;i++) {
                body.tick(sprint,true);var s=body.snapshot();
                assertEquals(CONSCIOUS,s.mode(),"sprint="+sprint+",tick="+i);
                assertEquals(1,s.consciousness(),.00001f,"sprint="+sprint+",tick="+i);
            }
            if (sprint) assertTrue(body.snapshot().energy()<.05f);
            else assertTrue(body.snapshot().energy()>.68f && body.snapshot().energy()<.72f,
                    "Walking should drain reserves more slowly than continuous sprinting");
            assertFalse(body.saveState().lastStandingSpent());assertEquals(0,body.saveState().lastStandingTicks());
        }
    }
    @Test void zeroEnergyIsPhysicalExhaustionNotAutomaticFainting() {
        var base=new BodyModel().snapshot();
        var exhausted=new BodySnapshot(1,1,1,0,0,72,CONSCIOUS,1,0,1,base.parts(),base.survival());
        var b=BodyModel.restore(exhausted);b.tick(false,false);
        assertEquals(CONSCIOUS,b.snapshot().mode());assertEquals(1,b.snapshot().consciousness());
        assertTrue(b.snapshot().energy()>0);
    }
    @Test void restRecoversEnergyWithoutAFalseWakeupCycle() {
        var b=new BodyModel();for(int i=0;i<1000;i++)b.tick(true,true);float spent=b.snapshot().energy();
        for(int i=0;i<600;i++)b.tick(false,false);
        assertTrue(b.snapshot().energy()>spent);assertEquals(CONSCIOUS,b.snapshot().mode());assertEquals(1,b.snapshot().consciousness());
    }
    @Test void lowOxygenAndOpiateRespiratoryDepressionStillImpairConsciousness() {
        var hypoxic=new BodyModel();hypoxic.reduceOxygen(.6f);assertEquals(UNCONSCIOUS,hypoxic.snapshot().mode());
        var sedated=new BodyModel();sedated.treat(BodyPart.LEFT_ARM,TreatmentKind.FENTANYL,1);
        assertTrue(sedated.snapshot().consciousness()<1);
    }

    @Test void fullFentanylSyringeCausesOverdoseWhilePartialDoseIsSafe() {
        var safe = new BodyModel();
        safe.damage(BodyPart.LEFT_ARM, 8f, DamageKind.CUT);
        safe.treat(BodyPart.LEFT_ARM, TreatmentKind.FENTANYL, 0.25f);
        for (int i = 0; i < 100; i++) safe.tick(false, false);
        assertTrue(safe.snapshot().oxygen() > 0.90f, "25% therapeutic fentanyl dose should not depress breathing");

        var od = new BodyModel();
        od.treat(BodyPart.LEFT_ARM, TreatmentKind.FENTANYL, 1.0f);
        assertTrue(od.snapshot().drug() >= 1.8f, "Full fentanyl syringe must cause high opiate overload");
        for (int i = 0; i < 250; i++) od.tick(false, false);
        assertTrue(od.snapshot().oxygen() < 0.70f, "Full fentanyl syringe must cause severe respiratory depression");
    }
    @Test void exhaustedBodiesRemainExhaustedAndConsciousAfterSaveRestore() {
        var b=new BodyModel();for(int i=0;i<1200;i++)b.tick(true,true);
        var restored=BodyModel.restoreState(b.saveState());assertEquals(b.snapshot().energy(),restored.snapshot().energy());
        assertEquals(CONSCIOUS,restored.snapshot().mode());assertEquals(1,restored.snapshot().consciousness());
    }
}
