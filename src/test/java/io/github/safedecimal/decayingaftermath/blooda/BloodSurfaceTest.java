package io.github.safedecimal.decayingaftermath.blooda;

import net.minecraft.core.Direction;
import net.minecraft.world.phys.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class BloodSurfaceTest {
    @Test void onlyExposedEdgesReachedByWetArea(){
        var block=new AABB(0,0,0,1,1,1);
        var p=new Vec3(.89,1,.8);
        assertNull(BloodSurface.edge(block,p,.28,Direction.NORTH));
        assertNull(BloodSurface.edge(block,p,.28,Direction.WEST));
        var east=BloodSurface.edge(block,p,.28,Direction.EAST);
        assertEquals(new Vec3(1,1,.8),east.point());
        assertEquals(.17,east.overflow(),1e-6);
        assertEquals(.2,east.room(),1e-6);
        assertNotNull(BloodSurface.edge(block,p,.28,Direction.SOUTH));
    }
    @Test void narrowPostAndSlabUseActualEdges(){
        var post=new AABB(-.625,0,.375,-.375,1.5,.625);
        var center=new Vec3(-.5,1.5,.5);
        assertEquals(-.375,BloodSurface.edge(post,center,.4,Direction.EAST).point().x);
        assertNull(BloodSurface.edge(post,center,.08,Direction.EAST));
        var slab=new AABB(-1,0,0,0,.5,1);
        assertEquals(.5,BloodSurface.edge(slab,new Vec3(-.15,.5,.7),.3,Direction.EAST).point().y);
    }
}
