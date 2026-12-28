package io.github.safedecimal.decayingaftermath.blooda;

import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;

public final class EdgeScene {
    public static void place(ServerLevel level){
        var floor=Blooda.floor(level);
        var center=new Vec3(15.88,183,15.85);
        floor.deposit(center,.28f,BloodDelta.POOL,level.getGameTime(),0x941e24);
        var edges=floor.marks.values().stream().filter(m->m.kind()==BloodDelta.RUNOFF
                &&m.point().distanceToSqr(center)<.5).toList();
        if(edges.size()!=2||edges.stream().anyMatch(m->m.face()!=Direction.EAST&&m.face()!=Direction.SOUTH
                ||m.yaw()<=.8||m.yaw()>1))throw new AssertionError("Corner runoff "+edges);
        System.out.println("BLOOD_EDGE_PASS "+edges);
    }
}
