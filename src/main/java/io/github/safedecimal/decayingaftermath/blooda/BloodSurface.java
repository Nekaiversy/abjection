package io.github.safedecimal.decayingaftermath.blooda;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Flat faces in world coordinates. The same collision geometry drives both clipping and runoff. */
final class BloodSurface {
    private BloodSurface(){}
    static List<AABB> tops(Level level,Vec3 center,double radius){
        List<AABB> result=new ArrayList<>(4);
        int y=(int)Math.floor(center.y-.001);
        for(int x=(int)Math.floor(center.x-radius);x<=Math.floor(center.x+radius);x++)
            for(int z=(int)Math.floor(center.z-radius);z<=Math.floor(center.z+radius);z++){
                for(int row=y;row>=y-1;row--){
                    var pos=new BlockPos(x,row,z);
                    if(!level.hasChunkAt(pos))continue;
                    var state=level.getBlockState(pos);
                    if(state.isAir()||!state.getFluidState().isEmpty())continue;
                    var shape=state.getBlock() instanceof SnowLayerBlock?state.getShape(level,pos):state.getCollisionShape(level,pos);
                    for(var box:shape.toAabbs()){
                        if(Math.abs(row+box.maxY-center.y)>.002)continue;
                        result.add(box.move(x,row,z));
                    }
                }
            }
        return result;
    }
    record Edge(Vec3 point,Direction side,double room,double overflow){}
    static Edge edge(AABB b,Vec3 center,double radius,Direction side){
        boolean x=side.getStepX()!=0;
        double a=x?b.minZ:b.minX, end=x?b.maxZ:b.maxX;
        double coordinate=Math.clamp(x?center.z:center.x,a,end);
        double boundary=switch(side){
            case EAST->b.maxX;case WEST->b.minX;case SOUTH->b.maxZ;case NORTH->b.minZ;
            default->throw new IllegalArgumentException();
        };
        var point=x?new Vec3(boundary,b.maxY,coordinate):new Vec3(coordinate,b.maxY,boundary);
        double reach=radius-point.distanceTo(center);
        double room=Math.min(coordinate-a,end-coordinate);
        return reach>.006&&room>.018?new Edge(point,side,room,reach):null;
    }
}
