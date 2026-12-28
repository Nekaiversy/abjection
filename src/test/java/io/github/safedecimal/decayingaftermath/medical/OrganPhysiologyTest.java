package io.github.safedecimal.decayingaftermath.medical;

import io.github.safedecimal.decayingaftermath.network.BodyPayload;
import io.github.safedecimal.decayingaftermath.server.SurvivalPersistence;
import io.netty.buffer.Unpooled;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.junit.jupiter.api.Test;
import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.Map;
import static org.junit.jupiter.api.Assertions.*;

class OrganPhysiologyTest {
    private static final BodyEnvironment REST = new BodyEnvironment(20,.25f,false,true,false,false,false,0,120,false,false);
    private static SurvivalModel reserves(float hydration,float nutrition,OrganSnapshot organs) {
        return new SurvivalModel(new SurvivalSnapshot(hydration,nutrition,37,0,0,1,1,0,0,0,0,0,1,0).withOrgans(organs));
    }
    @Test void swallowingTransfersThroughCompartmentsAndConservesFoodAndWater() {
        var organs=new OrganModel();organs.feed(.6f,.5f);
        assertEquals(.6f,organs.snapshot().stomachFood());
        var first=organs.digest(1,0,1,1);
        assertEquals(0,first.food());assertEquals(0,first.water());
        float food=0,water=0;
        for(int i=0;i<2200;i++) {var a=organs.digest(1,0,1,1);food+=a.food();water+=a.water();}
        var s=organs.snapshot();
        assertEquals(.6f,food+s.stomachFood()+s.intestinalFood(),.00004f);
        assertEquals(.5f,water+s.stomachWater()+s.intestinalWater(),.00004f);
        assertTrue(food>.59f);assertTrue(water>.49f);
    }
    @Test void finalBiteAndFullReservesRetainIngestedMassWithoutDestroyingIt() {
        var organs=new OrganModel();organs.feed(.9f,.1f);organs.feed(.4f,.4f);
        assertEquals(1,organs.snapshot().stomachFullness());
        for(int i=0;i<4000;i++)organs.digest(1,0,0,0);
        var s=organs.snapshot();
        assertEquals(1.3f,s.stomachFood()+s.intestinalFood(),.00005f);
        assertEquals(.5f,s.stomachWater()+s.intestinalWater(),.00005f);
        assertTrue(s.stomachFood()>.29f);
    }
    @Test void stomachPancreasAndIntestinesHaveDifferentCausalRoles() {
        var stomach=new OrganModel(OrganSnapshot.healthy().withHealth(OrganType.STOMACH,0));
        stomach.feed(.4f,.4f);
        for(int i=0;i<100;i++)assertEquals(0,stomach.digest(1,0,1,1).food());
        assertEquals(0,stomach.snapshot().intestinalFood());
        var pancreas=new OrganModel(OrganSnapshot.healthy().withHealth(OrganType.PANCREAS,0));
        pancreas.feed(.4f,.4f);float food=0,water=0;
        for(int i=0;i<1000;i++){var a=pancreas.digest(1,0,1,1);food+=a.food();water+=a.water();}
        assertEquals(0,food);assertTrue(water>.35f);assertTrue(pancreas.snapshot().intestinalFood()>.35f);
        var intestine=new OrganModel(OrganSnapshot.healthy().withHealth(OrganType.INTESTINES,0));
        intestine.feed(.4f,.4f);
        for(int i=0;i<1000;i++){var a=intestine.digest(1,0,1,1);assertEquals(0,a.food());assertEquals(0,a.water());}
        assertTrue(intestine.snapshot().intestinalWater()>.35f);
    }
    @Test void foodAndWaterDoNotInstantlyRefillSystemicReservesOrBypassCirculatoryFailure() {
        var model=reserves(.3f,.3f,OrganSnapshot.healthy());model.feed(.4f,.4f);
        assertEquals(.3f,model.nutrition());assertEquals(.3f,model.hydration());
        for(int i=0;i<300;i++)model.tick(REST,0,0,0);
        assertEquals(.3f,model.nutrition());assertEquals(.3f,model.hydration());
        for(int i=0;i<300;i++)model.tick(REST,0,0,1);
        assertTrue(model.nutrition()>.35f);assertTrue(model.hydration()>.45f);
    }
    @Test void heartAndLungsDetermineOxygenDeliveryAndRenalReserveToleratesOneKidney() {
        var healthy=reserves(1,1,OrganSnapshot.healthy());
        var heart=reserves(1,1,OrganSnapshot.healthy().withHealth(OrganType.HEART,.15f));
        var lungs=reserves(1,1,OrganSnapshot.healthy().withHealth(OrganType.LEFT_LUNG,0));
        assertEquals(1,healthy.oxygenDelivery(1));assertEquals(.2f,heart.oxygenDelivery(1),.00001f);
        assertEquals(.5f,lungs.oxygenDelivery(1));
        assertEquals(1,OrganSnapshot.healthy().withHealth(OrganType.LEFT_KIDNEY,0).kidneyFunction());
    }
    @Test void liverAndKidneysAffectChemicalClearanceAndFluidBalance() {
        var healthy=reserves(.7f,.7f,OrganSnapshot.healthy());
        var failure=reserves(.7f,.7f,OrganSnapshot.healthy().withHealth(OrganType.LIVER,0)
                .withHealth(OrganType.LEFT_KIDNEY,0).withHealth(OrganType.RIGHT_KIDNEY,0));
        healthy.poison(1);failure.poison(1);healthy.treat(TreatmentKind.COMBAT_STIMULANT,.5f);failure.treat(TreatmentKind.COMBAT_STIMULANT,.5f);
        for(int i=0;i<400;i++){healthy.tick(REST,0,0);failure.tick(REST,0,0);}
        assertTrue(failure.snapshot(0,1).toxin()>healthy.snapshot(0,1).toxin());
        assertTrue(failure.snapshot(0,1).stimulant()>healthy.snapshot(0,1).stimulant());
        assertTrue(failure.hydration()<healthy.hydration());assertTrue(failure.clottingFactor()<healthy.clottingFactor());
    }
    @Test void organFailureProlongsAntidepressantAndAnxiolyticExposure() {
        var healthy=reserves(.7f,.7f,OrganSnapshot.healthy());
        var failure=reserves(.7f,.7f,OrganSnapshot.healthy().withHealth(OrganType.LIVER,0)
                .withHealth(OrganType.LEFT_KIDNEY,0).withHealth(OrganType.RIGHT_KIDNEY,0));
        var environment=new BodyEnvironment(20,.25f,false,true,false,false,false,0,120,false,false,
                15,true,false,false,false,0,0,0,true);
        for(var model:new SurvivalModel[]{healthy,failure}) {
            model.treat(TreatmentKind.ANTIDEPRESSANT,.5f);model.treat(TreatmentKind.ANXIOLYTIC,.5f);
        }
        float antidepressant=failure.mental().antidepressant(),anxiolytic=failure.mental().anxiolytic();
        for(int i=0;i<400;i++){healthy.tick(environment,0,0);failure.tick(environment,0,0);}
        assertTrue(healthy.mental().antidepressant()<antidepressant-.005f);
        assertTrue(healthy.mental().anxiolytic()<anxiolytic-.04f);
        assertEquals(antidepressant,failure.mental().antidepressant(),.000001f);
        assertEquals(anxiolytic,failure.mental().anxiolytic(),.000001f);
    }
    @Test void pancreaticInsufficiencyRaisesCirculatingGlucoseButReducesCellularAvailability() {
        var model=new OrganModel(OrganSnapshot.healthy().withHealth(OrganType.PANCREAS,0));
        for(int i=0;i<2000;i++)model.tick(BodyEnvironment.temperate(false,false),1,1,1,1,0,0,0,37);
        assertTrue(model.snapshot().bloodGlucose()>1.5f);
        assertTrue(model.snapshot().glucoseAvailability()<.4f);
        assertTrue(model.strength()<.7f);
    }
    @Test void loadedWalkingFatiguesMusclesAndRestRestoresFunction() {
        var organs=new OrganModel();var walking=new BodyEnvironment(20,.25f,false,true,false,false,true,180,120,true,false);
        for(int i=0;i<1200;i++)organs.tick(walking,1,1,.8f,.8f,0,0,0,37);
        float strength=organs.strength();assertTrue(strength<.94f);assertTrue(strength>.6f);
        assertTrue(organs.snapshot().muscleFatigue(BodyPart.LEFT_LEG)>organs.snapshot().muscleFatigue(BodyPart.LEFT_ARM));
        for(int i=0;i<1200;i++)organs.tick(REST,1,1,.8f,.8f,0,0,0,37);
        assertTrue(organs.strength()>strength);assertEquals(1,organs.strength(),.0001f);
        var body=new BodyModel();body.damage(BodyPart.LEFT_LEG,8,DamageKind.BLUNT);
        assertTrue(body.snapshot().survival().organs().muscleCondition(BodyPart.LEFT_LEG)
                <=body.snapshot().part(BodyPart.LEFT_LEG).integrity());
    }
    @Test void digestionAndAnatomySurviveModelSaveNativePersistenceAndNetworkRoundTrip() {
        var body=new BodyModel();body.survival().adminSetSurvival(.3f,.3f,37,0,0,0);
        body.survival().organs().setHealth(OrganType.LIVER,.42f);body.survival().organs().setMuscle(BodyPart.RIGHT_ARM,.6f,.4f);
        body.consume(.55f,.45f);for(int i=0;i<150;i++)body.tick(REST);
        var expected=body.snapshot().survival();var restored=BodyModel.restoreState(body.saveState());
        assertEquals(expected,restored.snapshot().survival());
        var data=new HashMap<String,Object>();data.put("version",7);
        SurvivalPersistence.save(output(data),body.saveState());
        var loaded=BodyModel.restoreState(SurvivalPersistence.load(input(data),new BodyModel().saveState()));
        assertEquals(expected.organs(),loaded.snapshot().survival().organs());
        assertEquals(expected.carriedMassKg(),loaded.snapshot().survival().carriedMassKg());
        var b=new RegistryFriendlyByteBuf(Unpooled.buffer(),RegistryAccess.EMPTY);
        try {
            BodyPayload.CODEC.encode(b,new BodyPayload(body.snapshot().withBloodGroup(BloodGroup.O_POSITIVE)));
            assertEquals(expected,BodyPayload.CODEC.decode(b).snapshot().survival());assertEquals(b.writerIndex(),b.readerIndex());
        } finally {b.release();}
        var legacy=SurvivalPersistence.load(input(Map.of("version",6)),new BodyModel().saveState()).survivalState().snapshot();
        assertEquals(OrganSnapshot.healthy(),legacy.organs());
    }
    @Test void partialDrainageAndBothPuncturesSurvivePersistenceAndSyncWithoutChangingLegacyCollapse() {
        var body=new BodyModel();
        body.damage(BodyPart.TORSO,4,DamageKind.PUNCTURE,TorsoRegion.RIGHT_CHEST);
        body.damage(BodyPart.TORSO,7,DamageKind.PUNCTURE,TorsoRegion.LEFT_CHEST);
        body.treat(BodyPart.TORSO,TreatmentKind.CHEST_DRAIN,1);
        for(int i=0;i<50;i++)body.tick(REST);
        var saved=body.saveState();
        var expected=body.snapshot().survival().organs();
        assertTrue(expected.punctures().left()>expected.punctures().right());
        assertTrue(expected.punctures().right()>0);
        var data=new HashMap<String,Object>();
        data.put("version",9);
        SurvivalPersistence.save(output(data),saved);
        var loaded=BodyModel.restoreState(SurvivalPersistence.load(input(data),saved));
        assertTrue(loaded.saveState().wounds().chestDrain());
        assertEquals(expected,loaded.snapshot().survival().organs());
        var b=new RegistryFriendlyByteBuf(Unpooled.buffer(),RegistryAccess.EMPTY);
        try {
            BodyPayload.CODEC.encode(b,new BodyPayload(loaded.snapshot().withBloodGroup(BloodGroup.A_POSITIVE)));
            var copy=BodyPayload.CODEC.decode(b).snapshot();
            assertEquals(expected,copy.survival().organs());
            assertEquals(body.snapshot().survival().ventilation(),copy.survival().ventilation());
            assertEquals(0,b.readableBytes());
        } finally { b.release(); }
        for(int i=0;i<320;i++){body.tick(REST);loaded.tick(REST);}
        assertEquals(body.snapshot().oxygen(),loaded.snapshot().oxygen());
        assertFalse(loaded.snapshot().survival().organs().punctures().active());
        var old=Map.<String,Object>of("version",8,"survival",Map.of("lung_collapse",.25f,"chest_drain",true));
        var legacy=BodyModel.restoreState(SurvivalPersistence.load(input(old),new BodyModel().saveState()));
        assertEquals(LungInjury.NONE,legacy.snapshot().survival().organs().punctures());
        assertEquals(.75f,legacy.snapshot().survival().ventilation());
        legacy.tick(REST);
        assertEquals(.7506f,legacy.snapshot().survival().ventilation(),.00001f);
    }

    @Test void legacyPendingFoodMigratesOnceAndSnapshotsDefensivelyCopyAnatomy() {
        var original=new SurvivalModel.SavedState(SurvivalSnapshot.legacy(1),.4f,.3f);
        var migrated=SurvivalModel.restore(original);
        assertEquals(.4f,migrated.snapshot(0,1).organs().stomachFood());
        var restored=SurvivalModel.restore(migrated.save(0,1));
        assertEquals(.4f,restored.snapshot(0,1).organs().stomachFood());
        var state=restored.snapshot(0,1).organs();float[] health=state.health();health[0]=0;
        assertEquals(1,state.health(OrganType.HEART));
        assertFalse(new SurvivalSnapshot(.4f,.4f,37,0,0,1,1,0,0,0,0,0,1,0)
                .withOrgans(state.withDigestion(.96f,0,0,0,1,1)).canIngest(true));
    }
    @SuppressWarnings("unchecked") private static ValueInput input(Map<String,Object> data) {
        return (ValueInput)Proxy.newProxyInstance(ValueInput.class.getClassLoader(),new Class<?>[]{ValueInput.class},(p,m,args)->{
            String key=args!=null&&args.length>0?(String)args[0]:"";
            if(m.getName().equals("childOrEmpty"))return input((Map<String,Object>)data.getOrDefault(key,new HashMap<>()));
            if(m.getName().equals("getFloatOr")||m.getName().equals("getIntOr")||m.getName().equals("getBooleanOr"))return data.getOrDefault(key,args[1]);
            throw new UnsupportedOperationException(m.getName());
        });
    }
    private static ValueOutput output(Map<String,Object> data) {
        return (ValueOutput)Proxy.newProxyInstance(ValueOutput.class.getClassLoader(),new Class<?>[]{ValueOutput.class},(p,m,args)->{
            if(m.getName().equals("child")){var child=new HashMap<String,Object>();data.put((String)args[0],child);return output(child);}
            if(m.getName().startsWith("put")){data.put((String)args[0],args[1]);return null;}
            throw new UnsupportedOperationException(m.getName());
        });
    }
}
