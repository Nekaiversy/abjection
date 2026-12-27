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
    @Test void onlyDryBlocksAreUsedAtTheSurface() {
        var allowed=java.util.Set.of(Blocks.TUFF,Blocks.COARSE_DIRT,Blocks.ROOTED_DIRT,Blocks.GRAVEL,
                Blocks.PACKED_MUD,Blocks.SOUL_SOIL);
        var seen=new HashSet<>();
        for(int x=-96;x<96;x++) for(int z=-96;z<96;z++)
            seen.add(AshGenerator.ground(x,z,AshPlain.hash(x,z),AshPlain.path(x,z)));
        assertEquals(allowed,seen);
    }
    @Test void theBodyStaysGroundedAndTheSoulUsesEveryJoint() {
        for(int seed=0;seed<12;seed++) {
            var body=EchoPose.pose(Vec3.ZERO,.1f*seed,0,seed);
            assertEquals(15,body.size());
            for(var s:body) {
                double padding=(s.name().equals("head")?.5:.25)*.9375/16;
                double clearance=s.center().y-s.verticalExtent(s.rotation(),padding);
                assertEquals(0,clearance,.008,s.toString());
                assertTrue(s.bounds().minY>=0,s.toString());
                assertTrue(s.bounds().maxY<.66,s.toString());
            }
            for(int t=0;t<=170;t+=5) {
                var pose=EchoPose.pose(Vec3.ZERO,.1f*seed,AftermathPolicy.rise(t/20.),seed);
                for(int i=0;i<pose.size();i++) {
                    var part=pose.get(i);
                    assertEquals(body.get(i).half(),part.half());
                    assertEquals(1,part.rotation().lengthSquared(),1e-5);
                    if(i>0) assertTrue(part.center().distanceTo(pose.get(part.parent()).center())<.55);
                }
            }
            var soul=EchoPose.pose(Vec3.ZERO,.1f*seed,1,seed);
            assertTrue(soul.stream().allMatch(s->s.bounds().minY>1.4));
        }
    }
}
