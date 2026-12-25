package io.github.safedecimal.decayingaftermath.medical;

import org.junit.jupiter.api.Test;
import static io.github.safedecimal.decayingaftermath.medical.BodyPart.*;
import static io.github.safedecimal.decayingaftermath.medical.OrganType.*;
import static io.github.safedecimal.decayingaftermath.medical.TreatmentKind.*;
import static org.junit.jupiter.api.Assertions.*;

class OrganInteractionTest {
    private static final BodyEnvironment REST = new BodyEnvironment(20,.25f,false,true,false,false,false,0,120,false,false);
    private static final BodyEnvironment WALK = new BodyEnvironment(20,.25f,false,true,false,false,true,0,120,false,false);

    private static void tick(BodyModel body, BodyEnvironment env, int ticks) {
        for (int i=0; i<ticks; i++) body.tick(env);
    }

    private static BodyModel injured(TorsoRegion side) {
        var body = new BodyModel();
        body.projectile(TORSO,6,false,side);
        return body;
    }

    private static BodyModel failed(OrganType... types) {
        var body = new BodyModel();
        for (var type:types) body.survival().organs().setHealth(type,0);
        return body;
    }

    @Test void puncturesStayOnTheRecordedSideAndSpareOtherOrgans() {
        for (var side : new TorsoRegion[]{TorsoRegion.LEFT_CHEST, TorsoRegion.RIGHT_CHEST}) {
            var body=injured(side);
            var affected = side == TorsoRegion.LEFT_CHEST ? LEFT_LUNG : RIGHT_LUNG;
            var organs=body.snapshot().survival().organs();
            assertTrue(organs.punctures().active());
            assertTrue(organs.punctures().loss(affected)>0);
            for (var type:OrganType.values()) if (type!=affected) {
                assertEquals(1,organs.health(type));
                assertEquals(0,organs.punctures().loss(type));
            }
            assertFalse(body.snapshot().part(TORSO).foreignBody());
            assertEquals(0,body.saveState().wounds().lungCollapse());
            body.projectile(TORSO,5,true,side);
            assertTrue(body.snapshot().part(TORSO).foreignBody());
            assertEquals(.5f,body.snapshot().survival().ventilation(),.00001f);
            tick(body,REST,120);
            assertEquals(.5f,body.snapshot().survival().ventilation(),.00001f);
        }
        var body=new BodyModel();
        body.damage(RIGHT_ARM,8,DamageKind.PUNCTURE);
        body.damage(TORSO,3.99f,DamageKind.PUNCTURE);
        body.damage(TORSO,8,DamageKind.BLUNT);
        assertFalse(body.snapshot().survival().organs().punctures().active());
    }

    @Test void torsoCoordinatesSelectTheCorrectRegionAndAbdominalInjuriesSpareBreathing() {
        assertEquals(TorsoRegion.LEFT_CHEST,TorsoRegion.fromHit(.7,.1));
        assertEquals(TorsoRegion.RIGHT_CHEST,TorsoRegion.fromHit(.7,-.1));
        assertEquals(TorsoRegion.UNKNOWN,TorsoRegion.fromHit(.7,0));
        assertEquals(TorsoRegion.UNKNOWN,TorsoRegion.fromHit(Double.NaN,.1));
        var body=new BodyModel();
        body.projectile(TORSO,16,false,TorsoRegion.fromHit(.50,-.1));
        var first=body.snapshot().survival().organs();
        assertTrue(first.health(RIGHT_KIDNEY)<.5f);
        assertTrue(first.health(LIVER)<.5f);
        assertEquals(1,first.health(LEFT_KIDNEY));
        assertEquals(1,first.kidneyFunction());
        assertEquals(1,first.health(STOMACH));
        body.projectile(TORSO,14,false,TorsoRegion.fromHit(.55,.1));
        var both=body.snapshot().survival().organs();
        assertTrue(both.health(STOMACH)<1);
        assertTrue(both.kidneyFunction()<1);
        assertTrue(both.clearance()<first.clearance());
        assertEquals(first.health(LIVER),both.health(LIVER));
        assertEquals(1,both.lungFunction());
        assertFalse(both.punctures().active());
        tick(body,REST,80);
        assertTrue(body.snapshot().survival().toxin()>0);
    }

    @Test void oneLungReducesSaturationAndStaminaDuringExertionWithoutForcingADeathAtRest() {
        var rest=injured(TorsoRegion.LEFT_CHEST);
        var walk=injured(TorsoRegion.RIGHT_CHEST);
        var initial=rest.snapshot();
        tick(rest,REST,500);
        tick(walk,WALK,500);
        assertEquals(.5f,rest.snapshot().survival().ventilation(),.0001f);
        assertTrue(rest.snapshot().oxygen()<initial.oxygen());
        assertTrue(rest.snapshot().oxygen()>.65f);
        assertTrue(walk.snapshot().oxygen()<rest.snapshot().oxygen()-.05f);
        assertTrue(walk.snapshot().energy()<rest.snapshot().energy());
        assertTrue(MedicalPhysiology.respiratoryRate(rest.snapshot())>MedicalPhysiology.respiratoryRate(new BodyModel().snapshot()));
        assertFalse(SurvivalMovementPolicy.canSprint(rest.snapshot()));
        tick(rest,REST,800);
        assertEquals(BodySnapshot.Mode.CONSCIOUS,rest.mode());
        assertEquals(1,rest.snapshot().brainHealth(),.0001f);
        assertEquals(MedicalDeathPolicy.Crisis.NONE,MedicalDeathPolicy.crisis(rest.snapshot()));
        assertEquals(rest.snapshot().survival().oxygenDelivery(),rest.survival().oxygenDelivery(1));
    }

    @Test void twoPuncturesStopBreathingAndEventuallyUseTheExistingOxygenCrisis() {
        var body=injured(TorsoRegion.UNKNOWN);
        body.damage(TORSO,6,DamageKind.PUNCTURE);
        tick(body,REST,160);
        assertEquals(0,body.snapshot().survival().ventilation());
        assertEquals(0,MedicalPhysiology.respiratoryRate(body.snapshot()));
        assertTrue(body.snapshot().oxygen()<.7f);
        assertTrue(body.snapshot().oxygen()>0);
        boolean lastStand=false, oxygenCrisis=false;
        for (int i=0; i<2000 && body.mode()!=BodySnapshot.Mode.DEAD; i++) {
            body.tick(REST);
            if (body.mode()==BodySnapshot.Mode.LAST_STANDING) lastStand=true;
            if (body.mode()==BodySnapshot.Mode.DYING && MedicalDeathPolicy.crisis(body.snapshot())==MedicalDeathPolicy.Crisis.OXYGEN)
                oxygenCrisis=true;
        }
        assertTrue(lastStand);
        assertTrue(oxygenCrisis);
        assertEquals(BodySnapshot.Mode.DEAD,body.mode());
        assertFalse(body.treat(TORSO,CHEST_DRAIN,1));
        assertEquals(LungInjury.NONE,body.respawnAfterDeath().snapshot().survival().organs().punctures());
    }

    @Test void drainageRestoresBreathingOverTimeAndExpiresWithoutHealingTheUnderlyingTissue() {
        var body=injured(TorsoRegion.RIGHT_CHEST);
        body.treat(LEFT_ARM,CHEST_DRAIN,1);
        tick(body,REST,250);
        float low=body.snapshot().oxygen();
        assertEquals(1,body.snapshot().survival().organs().punctures().right());
        assertTrue(body.treat(TORSO,CHEST_DRAIN,1));
        assertEquals(low,body.snapshot().oxygen());
        tick(body,REST,140);
        var mid=body.snapshot().survival();
        assertTrue(mid.ventilation()>.5f && mid.ventilation()<1);
        assertTrue(body.saveState().wounds().chestDrain());
        var reloaded=BodyModel.restoreState(body.saveState());
        // At the slower resting oxygen rate, restored ventilation precedes full saturation.
        tick(reloaded,REST,1000);
        tick(body,REST,1000);
        assertEquals(body.snapshot().survival(),reloaded.snapshot().survival());
        assertEquals(body.snapshot().oxygen(),reloaded.snapshot().oxygen());
        assertTrue(body.snapshot().oxygen()>.98f);
        assertEquals(LungInjury.NONE,body.snapshot().survival().organs().punctures());
        assertTrue(body.snapshot().survival().organs().health(RIGHT_LUNG)<1);
        assertFalse(body.saveState().wounds().chestDrain());
        assertTrue(SurvivalMovementPolicy.canSprint(body.snapshot()));
        body.treat(TORSO,CHEST_DRAIN,1);
        body.damage(TORSO,4,DamageKind.PUNCTURE);
        tick(body,REST,240);
        assertEquals(1,body.snapshot().survival().organs().punctures().left());
        body.reset();
        assertEquals(OrganSnapshot.healthy(),body.snapshot().survival().organs());
        assertEquals(1,body.snapshot().oxygen());
    }

    @Test void fullReserveLeavesTimeForEarlyTreatmentAndARescueCancelsTheFatalCountdown() {
        var early=injured(TorsoRegion.LEFT_CHEST);
        early.projectile(TORSO,6,false,TorsoRegion.RIGHT_CHEST);
        tick(early,REST,MedicalSupplyPolicy.ticksPerFill(CHEST_DRAIN));
        assertEquals(BodySnapshot.Mode.CONSCIOUS,early.mode());
        assertTrue(early.treat(TORSO,CHEST_DRAIN,1));
        tick(early,REST,1000);
        assertEquals(BodySnapshot.Mode.CONSCIOUS,early.mode());
        assertFalse(early.saveState().lastStandingSpent());
        assertTrue(early.snapshot().oxygen()>.95f);

        var late=injured(TorsoRegion.LEFT_CHEST);
        late.projectile(TORSO,6,false,TorsoRegion.RIGHT_CHEST);
        for (int tick=0;tick<1000 && late.mode()!=BodySnapshot.Mode.DYING;tick++) late.tick(REST);
        assertEquals(BodySnapshot.Mode.DYING,late.mode());
        assertTrue(late.treat(TORSO,CHEST_DRAIN,1));
        tick(late,REST,BodyModel.DYING_TICKS+1);
        assertEquals(MedicalDeathPolicy.Crisis.NONE,MedicalDeathPolicy.crisis(late.snapshot()));
        assertEquals(BodySnapshot.Mode.CONSCIOUS,late.mode());
        assertEquals(-1,late.saveState().dyingTicks());
    }

    @Test void failedLungsWithoutAPunctureAlsoCannotReplenishOxygen() {
        var body=failed(LEFT_LUNG,RIGHT_LUNG);
        body.treat(TORSO,CHEST_DRAIN,1);
        tick(body,REST,100);
        assertEquals(0,MedicalPhysiology.respiratoryRate(body.snapshot()));
        assertTrue(body.snapshot().oxygen()<.8f);
        assertEquals(0,body.snapshot().survival().ventilation());
        assertEquals(0,body.snapshot().survival().organs().health(RIGHT_LUNG));
    }

    @Test void oneHealthyKidneyCompensatesAndHealthyControlsDoNotAccumulateWasteOrInfection() {
        for (var body:new BodyModel[]{new BodyModel(), failed(LEFT_KIDNEY), failed(RIGHT_KIDNEY)}) {
            tick(body,REST,24000);
            var b=body.snapshot();
            assertEquals(1,b.survival().organs().clearance());
            assertEquals(1,b.survival().organs().kidneyFunction());
            assertEquals(0,b.survival().toxin());
            assertEquals(0,b.survival().gutInfection());
            assertEquals(1,MedicalPhysiology.immunity(b));
            assertEquals(1,b.oxygen());
            assertEquals(BodySnapshot.Mode.CONSCIOUS,body.mode());
            for (var part:b.parts()) assertEquals(0,part.infection());
        }
    }

    @Test void reducedClearanceIncreasesUntreatedInfectionsButPreservesProtectionAndIncubation() {
        var healthy=new BodyModel();
        var renal=failed(LEFT_KIDNEY,RIGHT_KIDNEY);
        var hepatic=failed(LIVER);
        var both=failed(LEFT_KIDNEY,RIGHT_KIDNEY,LIVER);
        for (var body:new BodyModel[]{healthy,renal,hepatic,both}) {
            body.damage(LEFT_ARM,8,DamageKind.CUT);
            tick(body,REST,WoundInfection.INCUBATION_TICKS);
            assertEquals(0,body.snapshot().part(LEFT_ARM).infection());
            tick(body,REST,600);
            assertTrue(body.snapshot().part(LEFT_ARM).infection()>0);
            assertEquals(0,body.snapshot().part(RIGHT_ARM).infection());
        }
        for (var isolated:new BodyModel[]{renal,hepatic}) {
            assertTrue(isolated.snapshot().survival().toxin()>0);
            assertTrue(isolated.snapshot().survival().toxin()<both.snapshot().survival().toxin());
            assertTrue(isolated.snapshot().part(LEFT_ARM).infection()>healthy.snapshot().part(LEFT_ARM).infection());
            assertTrue(isolated.snapshot().part(LEFT_ARM).infection()<both.snapshot().part(LEFT_ARM).infection());
        }
        assertTrue(MedicalPhysiology.immunity(both.snapshot())<MedicalPhysiology.immunity(healthy.snapshot()));
        both.treat(LEFT_ARM,ANTISEPTIC,1);
        assertTrue(both.snapshot().part(LEFT_ARM).infectionDelta()<0);
        tick(both,REST,2400);
        assertEquals(0,both.snapshot().part(LEFT_ARM).infection());
    }

    @Test void combinedFailureProducesDelayedGutInfectionAndRestoringClearanceAllowsRecovery() {
        var body=failed(LEFT_KIDNEY,RIGHT_KIDNEY,LIVER);
        tick(body,REST,400);
        assertEquals(0,body.snapshot().survival().gutInfection());
        tick(body,REST,4200);
        var peak=body.snapshot().survival();
        assertTrue(peak.toxin()>.3f);
        assertTrue(peak.gutInfection()>.1f);
        assertEquals(0,peak.organs().clearance());
        var treated=BodyModel.restoreState(body.saveState());
        treated.treat(TORSO,ANTIBIOTICS,1);
        tick(treated,REST,400);
        assertTrue(treated.snapshot().survival().gutInfection()<peak.gutInfection());
        assertTrue(treated.snapshot().survival().toxin()>peak.toxin());
        body.survival().organs().setHealth(LIVER,1);
        body.survival().organs().setHealth(RIGHT_KIDNEY,1);
        tick(body,REST,400);
        assertTrue(body.snapshot().survival().toxin()<peak.toxin());
        assertTrue(body.snapshot().survival().gutInfection()<peak.gutInfection());
        assertEquals(0,body.withFreshBodyRememberingMental().snapshot().survival().toxin());
        assertEquals(0,body.respawnAfterDeath().snapshot().survival().gutInfection());
    }
}
