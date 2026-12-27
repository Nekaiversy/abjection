package io.github.safedecimal.decayingaftermath.anatomy;

import com.mojang.serialization.JsonOps;
import io.github.safedecimal.decayingaftermath.medical.BodyModel;
import io.github.safedecimal.decayingaftermath.medical.BodyPart;
import io.github.safedecimal.decayingaftermath.ragdola.RagPhysics;
import java.util.List;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.junit.jupiter.api.Test;
import static io.github.safedecimal.decayingaftermath.anatomy.LocalTrauma.Mechanism.*;
import static io.github.safedecimal.decayingaftermath.anatomy.MobInjuries.Role.*;
import static io.github.safedecimal.decayingaftermath.medical.BodyPart.*;
import static org.junit.jupiter.api.Assertions.*;

class SeveranceTest {
    @Test void mitigatedForceIncidenceToolAndRepeatedSiteMatter() {
        double chop=LocalTrauma.load(AXE,9,1,1,false);
        double graze=LocalTrauma.load(AXE,9,.12,1,false);
        assertTrue(chop>graze*5);
        assertTrue(LocalTrauma.load(EDGE,9,1,1,true)>LocalTrauma.load(EDGE,9,1,1,false));
        assertTrue(LocalTrauma.load(AXE,9,1,2,false)<chop);
        assertEquals(0,LocalTrauma.load(CRUSH,3,1,1,false));
        assertEquals(0,LocalTrauma.load(PROJECTILE,Float.NaN,1,1,false));
        var hits=new LocalTrauma();
        for (int i=0;i<100;i++) assertFalse(hits.strike("arm",.5,LocalTrauma.load(CRUSH,2,1,1,false),i));
        assertFalse(hits.strike("arm",.45,chop,100));
        assertFalse(hits.strike("arm",.9,chop,115));
        assertFalse(hits.strike("other",.45,chop,125));
        assertTrue(hits.strike("arm",.46,chop,130));
        assertFalse(hits.strike("arm",.46,chop,145));
        assertFalse(hits.strike("arm",.46,chop,560));
        assertTrue(new LocalTrauma().strike("leg",.3,LocalTrauma.load(BLAST,21,1,1,false),0));
    }

    @Test void playerSegmentsAndBloodTransferAreBoundedByWhatWasStillAttached() {
        assertEquals(0,Severance.playerCut(.14,3));
        assertEquals(1,Severance.playerCut(.48,3));
        assertEquals(2,Severance.playerCut(.87,3));
        assertEquals(1,Severance.playerCut(.87,2));
        assertEquals(-1,Severance.playerCut(.87,0));
        var body=new BodyModel();
        assertTrue(body.amputate(RIGHT_ARM,1));
        float before=body.snapshot().blood();
        float separated=body.transferLimbBlood(RIGHT_ARM,3,1);
        assertTrue(separated>0 && separated<.035);
        assertEquals(before,body.snapshot().blood()+separated,1e-6);
        assertFalse(body.amputate(RIGHT_ARM,1));
        assertEquals(0,body.transferLimbBlood(RIGHT_ARM,1,1));
        assertFalse(body.canGrip(RIGHT_ARM));
        assertTrue(body.canGrip(LEFT_ARM));
        assertTrue(body.snapshot().part(RIGHT_ARM).externalBleeding().arterial()>0);
    }

    private static Segment part(String name,BodyPart part,int parent,double x,double y,double h) {
        return new Segment(name,part,parent,new Vec3(x,y,0),new Vec3(.125,h,.125),new Quaternionf());
    }
    private static final List<Segment> RIG=List.of(
            part("/body",TORSO,-1,0,1.125,.375),part("/head",HEAD,0,0,1.75,.25),
            part("/left_arm",LEFT_ARM,0,.375,1.125,.375),part("/right_arm",RIGHT_ARM,0,-.375,1.125,.375),
            part("/left_leg",LEFT_LEG,0,.125,.375,.375),part("/right_leg",RIGHT_LEG,0,-.125,.375,.375));
    private static MobInjuries.Loss cut(int index,int keep) {
        var s=RIG.get(index);
        return new MobInjuries.Loss(s.name(),s.part(),s.part().isArm()?ARM:LEG,keep);
    }

    @Test void cutAndRepeatCutPartitionTheOriginalModelAndPersist() {
        var s=RIG.get(2).moved(new Vec3(30_000,72.4,-15_000),new Quaternionf().rotateXYZ(.9f,.62f,-1.3f));
        var kept=s.crop(0,10);
        var off=s.crop(10,16);
        assertEquals(s.half().y,kept.half().y+off.half().y,1e-8);
        assertEquals(0,kept.toWorld(new Vec3(0,-kept.half().y,0))
                .distanceTo(off.toWorld(new Vec3(0,off.half().y,0))),1e-6);
        var repeat=kept.crop(4,10);
        assertEquals(0,s.crop(4,10).center().distanceTo(repeat.center()),1e-6);
        assertThrows(IllegalArgumentException.class,()->kept.crop(0,16));
        var state=MobInjuries.State.HEALTHY.cut(cut(2,10)).cut(cut(2,4)).cut(cut(2,8));
        var saved=MobInjuries.State.CODEC.encodeStart(JsonOps.INSTANCE,state).getOrThrow();
        var loaded=MobInjuries.State.CODEC.parse(JsonOps.INSTANCE,saved).getOrThrow();
        assertEquals(state,loaded);
        assertEquals(1,loaded.losses().size());
        assertEquals(4,MobPosture.trim(RIG,loaded).get(2).slice().end());
        var chain=MobPosture.detached(RIG,2,10);
        assertEquals(1,chain.size());
        assertEquals(-1,chain.getFirst().parent());
        assertEquals(new Segment.Slice(10,16),new RagPhysics(chain,Vec3.ZERO).segments().getFirst().slice());
    }

    @Test void onlyTheCutChainLeavesTheRigAndChildrenRetainValidParentIndices() {
        var pose=List.of(RIG.getFirst(),part("left_upper_arm",LEFT_ARM,0,.35,1.3,.18),
                part("left_lower_arm",LEFT_ARM,1,.35,1,.12),part("left_hand",LEFT_ARM,2,.35,.82,.06),
                part("right_arm",RIGHT_ARM,0,-.35,1,.35),part("finger",RIGHT_ARM,4,-.35,.6,.05));
        var detached=MobPosture.detached(pose,2,0);
        assertEquals(List.of(-1,0),detached.stream().map(Segment::parent).toList());
        var loss=new MobInjuries.Loss("left_lower_arm",LEFT_ARM,ARM,0);
        var retained=MobPosture.trim(pose,MobInjuries.State.HEALTHY.cut(loss));
        assertEquals(List.of(-1,0,0,2),retained.stream().map(Segment::parent).toList());
        assertEquals("right_arm",retained.get(2).name());
    }

    @Test void movementPenaltyAppliesOnceAcrossForwardInputAndGroundAcceleration() {
        var both=MobInjuries.State.HEALTHY.cut(cut(4,5)).cut(cut(5,5));
        var one=both.cut(cut(2,0));
        var none=one.cut(cut(3,0));
        for (var state:List.of(MobInjuries.State.HEALTHY,both,one,none)) {
            double speed=state.speed(0);
            double scale=MobInjuries.movementFactor(speed,true);
            assertEquals(speed,scale*scale,1e-8);
            assertEquals(speed,MobInjuries.movementFactor(speed,false));
        }
        assertTrue(both.speed(0)>one.speed(0) && one.speed(0)>0);
        assertEquals(0,MobInjuries.movementFactor(none.speed(0),true));
    }

    @Test void sideSpecificAttackLossStumblingCrawlingAndImmobilityAreSeparateStates() {
        var base=MobInjuries.State.HEALTHY;
        var right=base.cut(cut(3,6));
        assertTrue(right.strength(false)<right.strength(true));
        assertEquals(0,right.cut(cut(2,0)).strength(false));
        var limp=base.cut(cut(4,5));
        assertTrue(limp.speed(0)>0 && limp.speed(0)<.5);
        var fallen=new MobInjuries.State(limp.losses(),32);
        assertEquals(0,fallen.speed(31));
        assertTrue(fallen.prone(31));
        assertFalse(fallen.prone(32));
        var crawl=limp.cut(cut(5,4));
        assertTrue(crawl.crawling() && crawl.speed(51)>0 && crawl.speed(51)<limp.speed(51));
        var flat=MobPosture.apply(RIG,crawl,Vec3.ZERO,new Quaternionf(),51,0,0,true);
        var reach=MobPosture.apply(RIG,crawl,Vec3.ZERO,new Quaternionf(),55,4,0,true);
        assertTrue(flat.getFirst().rotate(Vec3.Y_AXIS).z>.95);
        assertTrue(flat.stream().mapToDouble(s->s.bounds().maxY).max().orElseThrow()<.95);
        assertTrue(flat.get(2).center().distanceTo(reach.get(2).center())>.04);
        var still=crawl.cut(cut(2,0)).cut(cut(3,0));
        assertTrue(still.prone(999));
        assertEquals(0,still.speed(999));
        assertEquals(0,still.strength(false));
    }
}
