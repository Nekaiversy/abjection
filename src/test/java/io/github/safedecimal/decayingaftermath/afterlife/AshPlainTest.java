package io.github.safedecimal.decayingaftermath.afterlife;

import io.github.safedecimal.decayingaftermath.medical.AftermathPolicy;
import java.util.HashSet;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class AshPlainTest {
    @BeforeAll static void prepare() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }
    @Test void theClearingIsSharedClearAndLevel() {
        var spots=new HashSet<Vec3>();
        for(int i=0;i<64;i++) {
            var pos=AshPlain.arrival(i);
            spots.add(pos);
            assertEquals(AshPlain.FLOOR,AshPlain.height((int)pos.x,(int)pos.z));
            assertTrue(pos.distanceToSqr(new Vec3(.5,AshPlain.FLOOR,.5))<9);
        }
        assertEquals(16,spots.size());
        for(int x=-1;x<=0;x++) for(int z=-1;z<=1;z++) {
            var site=AshPlain.site(x,z);
            assertTrue(site.body());
            var center=new Vec3(site.x()+.5,AshPlain.FLOOR,site.z()+.5);
            assertTrue(spots.stream().noneMatch(p->p.distanceToSqr(center)<6.25));
        }
        for(int i=-6;i<=6;i++) for(int j=-6;j<=6;j++) {
            assertEquals(AshPlain.FLOOR,AshPlain.height(i,j));
            var s=AshPlain.site(Math.floorDiv(i,8),Math.floorDiv(j,8));
            if(s!=null&&s.tree()) assertFalse(s.near(i,j));
        }
    }
    @Test void sitesStayGroundedInsideTheirCellAcrossChunkBoundaries() {
        int trees=0,bodies=0;
        for(int x=-25;x<26;x++) for(int z=-25;z<26;z++) {
            var s=AshPlain.site(x,z);
            if(s==null) continue;
            if(s.body()) bodies++; else trees++;
            assertNotEquals(s.body(),s.tree());
            assertEquals(x,Math.floorDiv(s.x()-2,8)); assertEquals(x,Math.floorDiv(s.x()+2,8));
            assertEquals(z,Math.floorDiv(s.z()-2,8)); assertEquals(z,Math.floorDiv(s.z()+2,8));
            int height=AshPlain.height(s.x(),s.z());
            assertTrue(height>32 && height<54);
            for(int dx=-1;dx<=1;dx++) for(int dz=-1;dz<=1;dz++)
                assertEquals(height,AshPlain.height(s.x()+dx,s.z()+dz));
        }
        assertTrue(trees>600 && bodies>1200);
    }
    @Test void crouchLightsLeadBackToTheLanternWithoutOvershooting() {
        var arch=new Vec3(.5,AshPlain.FLOOR+.28,AshPlain.ARCH+.5);
        assertTrue(AshPlain.toArch(arch).arrived());
        assertEquals(arch,AshPlain.toArch(arch).spark(arch,8));
        for(int yaw=-180;yaw<180;yaw+=15) {
            var origin=arch.subtract(Vec3.directionFromRotation(0,yaw).scale(100)).add(0,7,0);
            var bearing=AshPlain.toArch(origin);
            assertFalse(bearing.arrived());
            assertEquals(1,Math.cos(bearing.relativeAngle(yaw)),1e-6);
            assertEquals(-1,Math.cos(bearing.relativeAngle(yaw+180)),1e-6);
            for(int d=0;d<=103;d++) {
                var spark=bearing.spark(origin,d);
                assertEquals(Math.max(0,bearing.distance()-d),Math.hypot(spark.x-arch.x,spark.z-arch.z),1e-6);
                assertEquals(AshPlain.height((int)Math.floor(spark.x),(int)Math.floor(spark.z))+.28,spark.y,1e-6);
            }
        }
    }
    @Test void onlyDryBlocksAreUsedAtTheSurface() {
        var allowed=java.util.Set.of(Blocks.TUFF,Blocks.COARSE_DIRT,Blocks.ROOTED_DIRT,Blocks.GRAVEL,
                Blocks.PACKED_MUD,Blocks.SOUL_SOIL);
        var seen=new HashSet<>();
        for(int x=-96;x<96;x++) for(int z=-96;z<96;z++)
            seen.add(AshGenerator.ground(x,z,AshPlain.hash(x,z),AshPlain.path(x,z)));
        assertEquals(allowed,seen);
    }
    @Test void theBodyStaysGroundedAndTheSoulUsesEveryJoint() {
        for(int seed=0;seed<64;seed++) {
            int bend=seed>>>3, spread=seed&7;
            int bits=(7-bend)<<14 | bend<<9 | spread<<6 | (seed&1);
            var body=EchoPose.pose(Vec3.ZERO,.1f*seed,0,bits);
            assertEquals(15,body.size());
            for(var s:body) {
                double padding=(s.name().equals("head")?.5:.25)*.9375/16;
                double clearance=s.center().y-s.verticalExtent(s.rotation(),padding);
                assertEquals(0,clearance,.008,s.toString());
                assertTrue(s.bounds().minY>=0,s.toString());
                assertTrue(s.bounds().maxY<.66,s.toString());
            }
            for(int t=0;t<=170;t+=5) {
                var pose=EchoPose.pose(Vec3.ZERO,.1f*seed,AftermathPolicy.rise(t/20.),bits);
                for(int i=0;i<pose.size();i++) {
                    var part=pose.get(i);
                    assertEquals(body.get(i).half(),part.half());
                    assertEquals(1,part.rotation().lengthSquared(),1e-5);
                    if(i>0) assertTrue(part.center().distanceTo(pose.get(part.parent()).center())<.55);
                    if(part.name().endsWith("upper_arm")) {
                        int side=part.name().startsWith("left")?1:-1;
                        var chest=pose.get(part.parent());
                        var corner=part.toWorld(new Vec3(-side*part.half().x,part.half().y,0));
                        var joint=chest.toLocal(corner);
                        assertEquals(side*chest.half().x,joint.x,1e-6);
                        assertTrue(Math.abs(joint.y)<=chest.half().y+1e-6);
                        assertEquals(0,joint.z,1e-6);
                    }
                }
            }
            var soul=EchoPose.pose(Vec3.ZERO,.1f*seed,1,bits);
            assertTrue(soul.stream().allMatch(s->s.bounds().minY>1.4));
        }
    }
}
