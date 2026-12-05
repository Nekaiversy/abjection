package io.github.safedecimal.decayingaftermath.medical;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static io.github.safedecimal.decayingaftermath.medical.BodyPart.*;
import static io.github.safedecimal.decayingaftermath.medical.TreatmentKind.*;

/** Pure model regression fixtures; no game/window bootstrap. */
class SurvivalModelTest {
    private static void ticks(BodyModel m,int count){for(int i=0;i<count;i++)m.tick(false,false);}
    @Test void burnsAndClosedBluntTraumaDoNotInventCutsOrBurnFractures() {
        BodyModel burn=new BodyModel(),blunt=new BodyModel();
        burn.damage(LEFT_ARM,8,DamageKind.BURN);blunt.damage(LEFT_ARM,8,DamageKind.BLUNT);
        assertEquals(0,burn.snapshot().part(LEFT_ARM).bleeding());assertFalse(burn.snapshot().part(LEFT_ARM).fractured());
        assertEquals(0,blunt.snapshot().part(LEFT_ARM).bleeding());ticks(blunt,4000);
        assertEquals(0,blunt.snapshot().part(LEFT_ARM).infection());
    }
    @Test void normalSplintedBoneRecoveryTakesTimeAndDoesNotComeFromPainkillers() {
        var model = new BodyModel();
        model.damage(LEFT_LEG, 8, DamageKind.BLUNT);
        assertTrue(model.treat(LEFT_LEG, SPLINT, 1));
        model.treat(TORSO, PAINKILLERS, 1);
        assertEquals(0f, model.snapshot().part(LEFT_LEG).boneRecovery());
        ticks(model, 20 * 60 * 2 - 1);
        assertTrue(model.snapshot().part(LEFT_LEG).fractured());
        ticks(model, 1);
        assertFalse(model.snapshot().part(LEFT_LEG).fractured());
        assertEquals(1f, model.snapshot().part(LEFT_LEG).boneRecovery());
    }
    @Test void moderateBluntImpactDislocatesAndCanBeReducedWhileSevereImpactBreaksInstead() {
        var model=new BodyModel();
        model.damage(LEFT_ARM,6,DamageKind.BLUNT);
        var injury=model.snapshot().part(LEFT_ARM);
        assertTrue(injury.dislocated());assertFalse(injury.fractured());
        assertEquals(1f,injury.dislocationRecovery());
        assertTrue(SurvivalMovementPolicy.limbPenalty(injury)>0);
        assertTrue(model.reduceDislocation(LEFT_ARM));
        assertFalse(model.snapshot().part(LEFT_ARM).dislocated());
        assertFalse(model.reduceDislocation(LEFT_ARM));

        model.adminSetDislocation(LEFT_LEG,true);
        model.damage(LEFT_LEG,8,DamageKind.FALL_IMPACT);
        assertTrue(model.snapshot().part(LEFT_LEG).fractured());
        assertFalse(model.snapshot().part(LEFT_LEG).dislocated());
    }
    @Test void snapshotsRejectJointInjuriesOnFracturedOrNonLimbParts() {
        var source=new BodyModel().snapshot();var parts=source.parts();
        var fractured=parts[LEFT_ARM.ordinal()];
        parts[LEFT_ARM.ordinal()]=new BodySnapshot.PartSnapshot(fractured.integrity(),fractured.externalBleeding(),
                fractured.pain(),true,fractured.bandaged(),fractured.splinted(),fractured.tourniquet(),
                fractured.infection(),fractured.disinfected(),fractured.anesthetized(),fractured.bandageCare(),
                fractured.burn(),fractured.internalBleeding(),fractured.openWound(),fractured.foreignBody(),
                0,fractured.coldInjury(),fractured.disinfectionTicks(),fractured.infectionDelta(),false,0,true,.5f);
        parts[BodyPart.TORSO.ordinal()]=parts[BodyPart.TORSO.ordinal()].withDislocation(true,.5f);
        var normalized=source.withParts(parts);
        assertFalse(normalized.part(LEFT_ARM).dislocated());
        assertFalse(normalized.part(BodyPart.TORSO).dislocated());
    }
    @Test void dislocationRecoveryProgressAndRemainingTimerSurviveModelSaveAndHealOverTime() {
        var model=new BodyModel();model.adminSetDislocation(RIGHT_LEG,true);
        ticks(model,100);
        float remaining=model.snapshot().part(RIGHT_LEG).dislocationRecovery();
        assertTrue(remaining<1f&&remaining>0f);
        var restored=BodyModel.restoreState(model.saveState());
        assertEquals(remaining,restored.snapshot().part(RIGHT_LEG).dislocationRecovery(),.00001f);
        ticks(restored,BodyModel.DISLOCATION_HEAL_TARGET/3-101);
        assertTrue(restored.snapshot().part(RIGHT_LEG).dislocated());
        restored.tick(false,false);
        assertFalse(restored.snapshot().part(RIGHT_LEG).dislocated());
        assertEquals(0,restored.snapshot().part(RIGHT_LEG).dislocationRecovery());
    }
    @Test void unsplintedFractureHealsWhileWalkingAndKeepsProgressOnReload() {
        var model = new BodyModel();
        model.damage(LEFT_LEG, 8, DamageKind.BLUNT);
        model.adminSetPart(LEFT_LEG, "integrity", .35f);
        for (int tick = 0; tick < 20 * 60 * 2; tick++) model.tick(false, true);
        assertEquals(.5f, model.snapshot().part(LEFT_LEG).boneRecovery());
        var restored = BodyModel.restoreState(model.saveState());
        assertEquals(.5f, restored.snapshot().part(LEFT_LEG).boneRecovery());
        for (int tick = 0; tick < 20 * 60 * 2 - 1; tick++) restored.tick(false, true);
        assertTrue(restored.snapshot().part(LEFT_LEG).fractured());
        restored.tick(false, true);
        assertFalse(restored.snapshot().part(LEFT_LEG).fractured());
    }
    @Test void aTourniquetPausesBoneRecoveryAndRemovalResumesWithoutResetting() {
        var model = new BodyModel();
        model.damage(LEFT_ARM, 8, DamageKind.BLUNT);
        ticks(model, 120);
        float progress = model.snapshot().part(LEFT_ARM).boneRecovery();
        assertTrue(progress > 0);
        assertTrue(model.treat(LEFT_ARM, TOURNIQUET, 1));
        ticks(model, 120);
        assertEquals(progress, model.snapshot().part(LEFT_ARM).boneRecovery());
        assertTrue(model.removeTourniquet(LEFT_ARM));
        ticks(model, 1);
        assertTrue(model.snapshot().part(LEFT_ARM).boneRecovery() > progress);
    }
    @Test void salineDoesNotRestoreErythrocytes() {
        BodyModel b=BodyModel.restore(new BodySnapshot(1,.4f,1,0,0,72,BodySnapshot.Mode.CONSCIOUS,1,new BodyModel().snapshot().parts()));
        float red=b.snapshot().survival().redCells();assertTrue(b.treat(TORSO,SALINE,1));
        assertEquals(red,b.snapshot().survival().redCells());assertTrue(b.snapshot().survival().plasma()>red);
        float capacity=b.snapshot().survival().oxygenDelivery();b.treat(TORSO,BLOOD_BAG,1);
        assertTrue(b.snapshot().survival().redCells()>red);assertTrue(b.snapshot().survival().oxygenDelivery()>capacity);
    }
    @Test void naloxoneDoesNotDeleteOpiateAndStarvationDoesNotDirectlyRemoveOxygen() {
        BodyModel b=new BodyModel();b.treat(LEFT_ARM,FENTANYL,1);float drug=b.snapshot().drug();
        b.treat(TORSO,NALOXONE,1);assertEquals(drug,b.snapshot().drug());assertTrue(b.snapshot().survival().antagonist()>0);
        float oxygen=b.snapshot().oxygen(),energy=b.snapshot().energy();b.starve(2);
        assertEquals(oxygen,b.snapshot().oxygen());assertTrue(b.snapshot().energy()<energy);
    }
    @Test void coldInjuryRejectsIceAndColdFluidIsNotMagicallyHeatedByCooling() {
        BodyModel b=new BodyModel();b.damage(LEFT_ARM,8,DamageKind.FROSTBITE);
        assertTrue(b.snapshot().part(LEFT_ARM).coldInjury());assertTrue(b.canTreat(LEFT_ARM,ICE_PACK));
        var cold=new SurvivalSnapshot(1,1,30,0,0,1,1,0,0,0,0,0,1,0);
        SurvivalModel m=new SurvivalModel(cold);m.cool(1);assertEquals(30,m.temperature());
    }
    @Test void laterContaminatedSipsDoNotResetExistingIncubation() {
        SurvivalModel m=new SurvivalModel();m.drinkContaminated(.2f,0);
        for(int i=0;i<800;i++)m.tick(BodyEnvironment.temperate(false,false),0,0);
        m.drinkContaminated(.2f,0);assertEquals(400,m.save(0,1).incubationTicks());
        for(int i=0;i<800;i++)m.tick(BodyEnvironment.temperate(false,false),0,0);
        assertTrue(m.snapshot(0,1).gutInfection()>0);
    }
    @Test void fittedTourniquetDoesNotCreateBleedingAfterItsWoundClotted() {
        BodyModel b=new BodyModel();b.damage(LEFT_LEG,8);b.treat(LEFT_LEG,TOURNIQUET,1);ticks(b,9000);
        assertEquals(0,b.saveState().wounds().suppressedFlows()[LEFT_LEG.ordinal()].total());
        assertTrue(b.removeTourniquet(LEFT_LEG));assertEquals(0,b.snapshot().part(LEFT_LEG).bleeding());
        assertFalse(b.removeTourniquet(LEFT_LEG));
    }
    @Test void healingCareCannotBypassIschemiaOrLowErythrocyteMass() {
        BodyModel b=new BodyModel();b.damage(LEFT_ARM,8);b.treat(LEFT_ARM,TOURNIQUET,1);
        float before=b.snapshot().part(LEFT_ARM).integrity();b.treat(LEFT_ARM,HEALING_POTION,1);b.treat(LEFT_ARM,REGENERATION_POTION,1);
        ticks(b,100);assertEquals(before,b.snapshot().part(LEFT_ARM).integrity());
        var p=new BodyModel().snapshot().parts();p[LEFT_ARM.ordinal()]=new BodySnapshot.PartSnapshot(.6f,0,.2f,false,false,false,false);
        var s=new SurvivalSnapshot(1,1,37,0,0,1,.1f,0,0,0,0,0,1,0);
        BodyModel anemic=BodyModel.restore(new BodySnapshot(1,s.bloodVolume(),1,.2f,0,72,BodySnapshot.Mode.CONSCIOUS,1,1,1,p,s));
        anemic.treat(LEFT_ARM,HEALING_POTION,1);ticks(anemic,100);
        assertEquals(.6f,anemic.snapshot().part(LEFT_ARM).integrity());
    }
    @Test void supernaturalLastStandingStillRestoresItsOriginalReserves() {
        BodyModel b=new BodyModel();b.damage(HEAD,34);var s=b.snapshot();
        assertEquals(BodySnapshot.Mode.LAST_STANDING,s.mode());assertEquals(.75f,s.part(HEAD).integrity());
        assertTrue(s.blood()>=.5f);assertEquals(1,s.oxygen());assertEquals(1,s.energy());
        assertEquals(BodyModel.LAST_STANDING_TICKS,b.saveState().lastStandingTicks());
    }

    @Test void extremeHyperthermiaDehydratesAndInjuresTissueWithoutBoilingBlood() throws Exception {
        BodyModel b = new BodyModel();
        b.survival().adminSetSurvival(Float.NaN, Float.NaN, 44.5f, Float.NaN, Float.NaN, Float.NaN);
        var hotEnv = new BodyEnvironment(85f, 0.25f, false, true, false, false, false, 0, 32, true, true);
        float initBlood = b.snapshot().blood();
        float initBrain = b.snapshot().brainHealth();
        float initRedCells = b.snapshot().survival().redCells();
        float initLostBlood = b.snapshot().survival().bloodLostLiters();
        for (int i = 0; i < 120; i++) b.tick(hotEnv);
        var after = b.snapshot();
        assertTrue(after.blood() < initBlood, "Extreme heat dehydrates plasma");
        assertEquals(initRedCells,after.survival().redCells(),.000001f,"Hyperthermia does not boil erythrocytes");
        assertEquals(initLostBlood,after.survival().bloodLostLiters(),.000001f,"Sweat is not hemorrhage");
        assertTrue(after.brainHealth() < initBrain, "Hyperthermia must impair brain health");
        assertTrue(after.part(TORSO).integrity() < 1.0f);
        assertFalse(b.drainPendingThoughts().isEmpty(), "Hyperthermia should emit a thought warning");

        assertNotNull(getClass().getClassLoader().getResource("assets/abjection/textures/gui/procedures/heat_overlay.png"));
        String mc = java.nio.file.Files.readString(java.nio.file.Path.of(
                "src/main/java/io/github/safedecimal/decayingaftermath/client/MedicalClient.java"));
        assertTrue(mc.contains("\"heat_overlay\""));
        String sms = java.nio.file.Files.readString(java.nio.file.Path.of(
                "src/main/java/io/github/safedecimal/decayingaftermath/server/ServerMedicalSystem.java"));
        assertTrue(sms.contains("setTicksFrozen"));
    }
}
