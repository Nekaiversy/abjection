package io.github.safedecimal.decayingaftermath.blooda;

import java.util.*;
import java.util.function.IntSupplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

import static io.github.safedecimal.decayingaftermath.blooda.BloodDelta.*;

/** Server-side surface marks only. No entities, block mutations, or forced chunk loads. */
final class BloodFloor {
    private static final int LIMIT=Blooda.limit("maxMarks",512,32,4096);
    private static final int BUDGET=Blooda.limit("depositsPerTick",32,4,128);
    static final int LIFETIME=Blooda.limit("markTicks",1200,100,7200);
    final Map<Integer,Mark> marks=new LinkedHashMap<>();
    private final Map<LivingEntity,Steps> soles=new IdentityHashMap<>();
    private final ServerLevel level;
    private final IntSupplier serial;
    private int deposits;

    BloodFloor(ServerLevel level, IntSupplier serial) { this.level=level;this.serial=serial; }
    boolean full() { return deposits>=BUDGET; }
    boolean empty() { return marks.isEmpty() && soles.isEmpty(); }

    static HitResult trace(Level level,Vec3 from,Vec3 to) {
        if (!level.hasChunksAt(BlockPos.containing(Math.min(from.x,to.x), Math.min(from.y,to.y),Math.min(from.z,to.z)),
                BlockPos.containing(Math.max(from.x,to.x),Math.max(from.y,to.y),Math.max(from.z,to.z)))) return null;
        var hit=level.clip(new ClipContext(from,to,ClipContext.Block.COLLIDER,ClipContext.Fluid.ANY,CollisionContext.empty()){
            @Override public VoxelShape getBlockShape(BlockState state,BlockGetter world,BlockPos pos) {
                // Match the visible snow surface used by prone bodies, including single layers.
                return state.getBlock() instanceof SnowLayerBlock ? state.getShape(world,pos) : super.getBlockShape(state,world,pos);
            }
        });
        if (hit.getType()!=HitResult.Type.BLOCK || !level.getFluidState(hit.getBlockPos()).isEmpty()) return null;
        return hit;
    }
    static boolean supported(Level level,Vec3 point,Direction face) {
        Vec3 normal=face.getUnitVec3().scale(.025);
        var hit=trace(level,point.add(normal),point.subtract(normal));
        return hit!=null && hit.getLocation().distanceToSqr(point)<.0002;
    }
    private void add(Mark m) {
        if (marks.size()>=LIMIT && !marks.containsKey(m.id())) marks.remove(marks.keySet().iterator().next());
        marks.put(m.id(),m);
    }
    void deposit(Vec3 from,float area,int kind,long now,int rgb) {
        if (full()) return;
        deposits++;
        var hit=trace(level,from.add(0,.04,0),from.add(0,-3,0));
        if (hit==null) return;
        Vec3 p=hit.getLocation();
        // Keep the oldest centre, merging wet neighbours on the same horizontal surface.
        Mark merged=null;
        double radius=Math.sqrt(area);
        var it=marks.values().iterator();
        while (it.hasNext()) {
            Mark other=it.next();
            if (other.kind()!=kind || Math.abs(other.point().y-p.y)>.018 || now-other.touched()>450) continue;
            double reach=other.size()+radius*.7;
            if (other.point().distanceToSqr(p)>reach*reach) continue;
            if (merged==null) {
                if (other.size()>=.62f && now-other.touched()<40 && rgb==other.rgb()) return;
                merged=other;
                p=other.point();
            } else it.remove();
            // Blend by wet surface area before capping the visible radius.
            double oldArea=other.size()*other.size();
            double total=radius*radius+oldArea;
            int tint=kind==SLIME ? other.rgb() : BloodColor.aged(other.rgb(),now-other.touched());
            rgb=BloodColor.mix(rgb,tint,oldArea/total);
            radius=Math.min(.62,Math.sqrt(total));
            if (radius>=.62) break;
        }
        var pool=new Mark(merged==null?serial.getAsInt():merged.id(),p,Direction.UP,kind,(float)radius,0,now,255,rgb);
        if(merged==null)add(pool);else marks.put(pool.id(),pool);
        if(kind==POOL&&radius>.065)spill(pool,now);
    }
    // Trace the exposed wall at the actual lip. The mark carries its supported length
    // in the otherwise unused yaw field. Never trace across an unloaded chunk.
    private void spill(Mark pool,long now) {
        int remaining=2;
        for(var box:BloodSurface.tops(level,pool.point(),pool.size())){
            for(var side:Direction.Plane.HORIZONTAL){
                var edge=BloodSurface.edge(box,pool.point(),pool.size(),side);
                if(edge==null)continue;
                var normal=side.getUnitVec3();
                Vec3 lip=edge.point().add(0,-.008,0);
                if(supported(level,edge.point().add(normal.scale(.025)),Direction.UP)
                        ||!supported(level,lip,side))continue;
                float width=(float)Math.min(edge.room()*.85,.028+Math.min(.085,edge.overflow()*.35));
                double length=.008;
                double limit=Math.min(3,.35+edge.overflow()*7+pool.size());
                for(double t=.04;t<=limit;t+=.0625){
                    Vec3 test=lip.add(0,-t,0);
                    if(!supported(level,test,side)
                            ||supported(level,test.add(normal.scale(.03)),Direction.UP))break;
                    length=t;
                }
                if(length<.035)continue;
                // One stream per source and face. Refilling does not restart the animation.
                int id=serial.getAsInt();
                long started=now;
                for(var prior:marks.values())if(prior.kind()==RUNOFF&&prior.face()==side
                        &&prior.point().distanceToSqr(lip)<.012){
                    id=prior.id();
                    if(now-prior.touched()<150)started=prior.touched();
                    break;
                }
                add(new Mark(id,lip,side,RUNOFF,width,(float)length,started,245,pool.rgb()));
                if(--remaining==0)return;
            }
        }
    }

    void tick(long now) {
        deposits=0;
        int probes=0;
        var it=marks.values().iterator();
        while (it.hasNext()) {
            Mark m=it.next(); long age=now-m.touched();
            if (age>LIFETIME || (m.id()+now)%20==0 && !supported(level,m.point(),m.face())) {it.remove();continue;}
            if (m.kind()!=POOL || age>450 || (m.id()+now)%6!=0 || probes>=24) continue;
            probes++;
            double radius=m.size()*2;
            var area=AABB.ofSize(m.point().add(0,.08,0),radius,.24,radius);
            for (var e:level.getEntitiesOfClass(LivingEntity.class,area,
                    e->(e instanceof Player || e instanceof Mob) && e.onGround() && !e.isSpectator() && e.isAlive())) {
                if (soles.size()>128 || Math.abs(e.getY()-m.point().y)>.16) continue;
                var steps=soles.computeIfAbsent(e,k->new Steps(e.position()));
                int tint=BloodColor.aged(BloodColor.deposit(m.rgb(),m.id()),age);
                steps.rgb=steps.remaining==0 ? tint : BloodColor.mix(steps.rgb,tint,.7);
                steps.wet=now; steps.remaining=7;
            }
        }
        var walks=soles.entrySet().iterator();
        while (walks.hasNext()) {
            var item=walks.next(); var e=item.getKey();var s=item.getValue();
            if (s.remaining<1 || e.level()!=level || !e.isAlive() || e.isRemoved() || e.isInWater()
                    || now-s.wet>200 || e.isSpectator()) {walks.remove();continue;}
            double d=e.position().distanceToSqr(s.last);
            if (d>25) { walks.remove();continue; }
            if (d<.21 || !e.onGround() || full()) continue;
            s.last=e.position(); s.left=!s.left;
            float yaw=(float)Math.toRadians(-e.yBodyRot);
            float size=Math.clamp(e.getBbWidth()*.18f,.05f,.19f);
            Vec3 step=e.position().add(new Vec3((s.left?1:-1)*size,0,0).yRot(yaw));
            deposits++;
            var hit=trace(level,step.add(0,.16,0),step.add(0,-.26,0));
            if (hit==null) continue;
            add(new Mark(serial.getAsInt(),hit.getLocation(),Direction.UP,s.left?LEFT:RIGHT,size,yaw,now,s.remaining--*32,s.rgb));
        }
    }
    private static final class Steps {
        Vec3 last;
        boolean left;
        long wet;
        int remaining, rgb;
        Steps(Vec3 last) { this.last=last; }
    }
}
