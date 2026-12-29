package io.github.safedecimal.decayingaftermath.blooda;

import com.mojang.serialization.JsonOps;
import io.github.safedecimal.decayingaftermath.anatomy.Segment;
import io.github.safedecimal.decayingaftermath.medical.BleedProfile;
import io.github.safedecimal.decayingaftermath.medical.BodyPart;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.junit.jupiter.api.Test;
import static io.github.safedecimal.decayingaftermath.blooda.BloodDelta.*;
import static org.junit.jupiter.api.Assertions.*;

class BloodFlowTest {
    @Test void pressurePulsesAndVisibleVolumesDistinguishAllThreeChannels() {
        int cap=BloodFlow.pressure(new BleedProfile(.1f,0,0));
        int vein=BloodFlow.pressure(new BleedProfile(0,.1f,0));
        int artery=BloodFlow.pressure(new BleedProfile(0,0,.1f));
        assertTrue(artery>vein && vein>cap);
        assertTrue(BloodFlow.rate(ARTERY,artery)>BloodFlow.rate(VEIN,vein)*3);
        assertTrue(BloodFlow.rate(VEIN,vein)>BloodFlow.rate(CAPILLARY,cap)*3);
        int jet=0,trickle=0,seep=0,dead=0;
        for (int tick=0;tick<120;tick++) {
            jet+=BloodFlow.drops(ARTERY,artery,80,tick);
            trickle+=BloodFlow.drops(VEIN,vein,80,tick);
            seep+=BloodFlow.drops(CAPILLARY,cap,80,tick);
            int passive=BloodFlow.drops(ARTERY,artery,0,tick);
            assertTrue(passive<=1);
            dead+=passive;
        }
        assertTrue(jet>trickle*3 && trickle>seep*3);
        assertTrue(dead>0 && dead<jet);
        assertEquals(0,BloodFlow.drops(ARTERY,0,80,0));
        assertEquals(0,BloodFlow.pressure(BleedProfile.NONE));
    }

    @Test void capillariesNeverSprayOrFeedPoolsEvenAtHighDamageOrPulse() {
        assertEquals(CAPILLARY,BloodFlow.mobStream(PUNCTURE,4));
        assertEquals(VEIN,BloodFlow.mobStream(PUNCTURE,9));
        assertEquals(ARTERY,BloodFlow.mobStream(PUNCTURE,15));
        assertEquals(VEIN,BloodFlow.mobStream(SCRAPE,20));
        assertTrue(new BleedProfile(1,0,0).flow() <= .004f);
        for(int size=1;size<=24;size++) {
            assertEquals(0,BloodFlow.burst(CAPILLARY,size));
            assertTrue(BloodFlow.initial(CAPILLARY,size)<=2);
        }
        for(int force:new int[]{1,2,6,32}) {
            assertEquals(0,BloodFlow.poolArea(CAPILLARY,force));
            assertEquals(0,BloodFlow.drops(CAPILLARY,force,240,0));
            int count=0;
            for(int age=1;age<=1200;age++) count+=BloodFlow.drops(CAPILLARY,force,240,age);
            assertTrue(count>0 && count<20);
        }
    }

    @Test void transferCannotRefillAnEmptyCorpseAndSurvivesChunkSerialization() {
        var state=new MobBlood(.06f,List.of(wound()));
        var data=MobBlood.CODEC.encodeStart(JsonOps.INSTANCE,state).getOrThrow();
        var restored=MobBlood.CODEC.parse(JsonOps.INSTANCE,data).getOrThrow();
        assertEquals(state,restored);
        float remaining=state.remaining();
        int force=state.wounds().getFirst().pressure();
        for (int tick=0;tick<500;tick++) {
            int next=BloodFlow.passive(ARTERY,24,force,tick,remaining);
            assertTrue(next<=force);
            remaining=BloodFlow.spend(remaining,BloodFlow.rate(ARTERY,next),1);
            assertTrue(remaining>=0);
            force=next;
        }
        assertEquals(0,force);
        assertEquals(0,BloodFlow.passive(ARTERY,24,32,0,0));
        assertEquals(0,BloodFlow.spend(.001f,.3f,.25f));
        assertEquals(0,BloodFlow.spend(0,1,1));
        assertEquals(0,BloodFlow.clotted(CAPILLARY,5,80));
        assertTrue(BloodFlow.clotted(ARTERY,20,80)>0);
    }

    private static Wound wound() {
        return new Wound("upper",BodyPart.LEFT_ARM,new Vec3(0,0,1),Direction.SOUTH,CUT,24,ARTERY,29,0,0,0x802019);
    }
    private static Segment part(String name,double y,Quaternionf rotation) {
        return new Segment(name,BodyPart.LEFT_ARM,-1,new Vec3(0,y,0),new Vec3(.12,.16,.12),rotation);
    }

    @Test void aSecondCutKeepsEachWoundOnTheSamePatchOfSkin() {
        var previous=part("upper",1,new Quaternionf().rotateXYZ(.4f,1.3f,-.2f)).crop(0,12);
        var kept=previous.crop(0,5);
        var removed=previous.crop(5,12);
        for (double y:new double[]{1,.73,.31,0,-.2,-.91,-1}) {
            var w=new Wound("upper",BodyPart.LEFT_ARM,new Vec3(.3,y,1),Direction.SOUTH,
                    CUT,17,VEIN,6,0,97,0x84080a);
            var result=BloodFlow.partition(w,removed.slice());
            assertEquals(y<=1-10./12,result.detached());
            var found=result.wound();
            assertEquals(0,w.point(previous).distanceTo(found.point(result.detached()?removed:kept)),1e-6);
            assertEquals(w.pressure(),found.pressure());
            assertEquals(w.born(),found.born());
            assertSame(w,BloodFlow.partition(w,Segment.Slice.FULL).wound());
        }
    }

    @Test void gravityPassesASeamAndReleasesTheBeadAtTheLastRim() {
        var upper=part("upper",.48,new Quaternionf());
        var lower=part("lower",.16,new Quaternionf());
        var flow=new SurfaceFlow();
        flow.start(upper,wound(),0);
        var released=new ArrayList<Vec3>();
        for (int t=1;t<60;t++) flow.tick(List.of(upper,lower),t,(point,v,color) -> released.add(point));
        assertTrue(flow.snapshot().stream().anyMatch(s -> s.bone().equals("lower")));
        assertEquals(1,released.size());
        assertTrue(released.getFirst().y<.03);
        flow.tick(List.of(upper,lower),400,(p,v,c)->fail());
        assertTrue(flow.snapshot().isEmpty());
    }

    @Test void gravityRemainsVerticalOnARotatedArmAndDisappearingBonesCannotSpray() {
        var segment=part("upper",1,new Quaternionf().rotationZ((float)Math.PI/2));
        var flow=new SurfaceFlow();
        flow.start(segment,wound(),0);
        for (int t=1;t<=3;t++) flow.tick(List.of(segment),t,(p,v,c)->fail());
        var last=flow.snapshot().getLast();
        assertTrue(last.unit().x<-.1);
        assertEquals(1,last.unit().z,1e-6);
        flow.tick(List.of(),4,(p,v,c)->fail());
        assertFalse(flow.moving());
    }
}
