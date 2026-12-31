package io.github.safedecimal.decayingaftermath.blooda;

import java.util.*;
import java.util.function.IntSupplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.phys.BlockHitResult;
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

    void restore(List<Mark> saved,long now) {
        for (Mark m:saved) {
            if (m.touched()<0 || m.touched()>now || now-m.touched()>LIFETIME) continue;
            add(new Mark(serial.getAsInt(),m.point(),m.face(),m.kind(),m.size(),m.yaw(),m.touched(),m.strength(),m.rgb()));
        }
    }

    static BlockHitResult trace(Level level,Vec3 from,Vec3 to) {
        var hit=contact(level,from,to);
        return hit!=null && level.getFluidState(hit.getBlockPos()).isEmpty() ? hit : null;
    }
    static BlockHitResult contact(Level level,Vec3 from,Vec3 to) {
        if (!level.hasChunksAt(BlockPos.containing(Math.min(from.x,to.x), Math.min(from.y,to.y),Math.min(from.z,to.z)),
                BlockPos.containing(Math.max(from.x,to.x),Math.max(from.y,to.y),Math.max(from.z,to.z)))) return null;
        var hit=level.clip(new ClipContext(from,to,ClipContext.Block.COLLIDER,ClipContext.Fluid.ANY,CollisionContext.empty()){
            @Override public VoxelShape getBlockShape(BlockState state,BlockGetter world,BlockPos pos) {
                // Match the visible snow surface used by prone bodies, including single layers.
                return state.getBlock() instanceof SnowLayerBlock ? state.getShape(world,pos) : super.getBlockShape(state,world,pos);
            }
        });
        if (hit.getType()!=HitResult.Type.BLOCK) return null;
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
        var surface=BloodSurfaceMaterial.of(level.getBlockState(hit.getBlockPos()));
        double radius=Math.min(.62,Math.sqrt(area)*surface.spread);
        // Keep the oldest centre, merging wet neighbours on the same horizontal surface.
        Mark merged=null;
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
        if(kind!=POOL || radius<=.065)return;
        if(surface==BloodSurfaceMaterial.WOOL) {
            if(radius>=.16) seep(pool,now);
        } else spill(pool,now);
    }

    // Only saturated wool with an exposed underside can bleed through a block.
    private void seep(Mark pool,long now) {
        var pos=BloodSurfaceMaterial.support(pool.point(),Direction.UP);
        if(!level.hasChunkAt(pos) || !level.getBlockState(pos).is(net.minecraft.tags.BlockTags.WOOL)
                || !level.getBlockState(pos.below()).isAir())return;
        var underside=new Vec3(pool.point().x,pos.getY(),pool.point().z);
        if(!supported(level,underside,Direction.DOWN))return;
        for(var m:marks.values())if(m.kind()==SEEP && m.point().distanceToSqr(underside)<.05
                && now-m.touched()<100)return;
        double room=Math.min(.5-Math.abs(underside.x-pos.getX()-.5),.5-Math.abs(underside.z-pos.getZ()-.5));
        if(room>.025)add(new Mark(serial.getAsInt(),underside,Direction.DOWN,SEEP,
                (float)Math.min(room,pool.size()*.65),0,now,202,pool.rgb()));
    }

    // A bounded subset of the burst is authoritative; the fine spray stays client-side.
    void impact(Vec3 point,Vec3 normal,int intensity,long now,int rgb) {
        for(int i=0;i<Math.min(5,1+intensity/10) && !full();i++) {
            deposits++;
            var r=level.getRandom();
            var aim=normal.scale(.9+r.nextDouble()).add(r.nextDouble()-.5,r.nextDouble()-.6,r.nextDouble()-.5);
            var hit=trace(level,point,point.add(aim.scale(1.7)));
            if(hit==null)continue;
            var face=hit.getDirection();
            var profile=BloodSurfaceMaterial.of(level.getBlockState(hit.getBlockPos()));
            int kind=face==Direction.DOWN?CEILING:face==Direction.UP?STAIN:SIDE;
            float size=(.036f+r.nextFloat()*.079f)*profile.spread;
            float length=kind==SIDE?trail(level,hit.getLocation(),face,size*6*profile.runoff):0;
            add(new Mark(serial.getAsInt(),hit.getLocation(),face,kind,size,length,now,232,rgb));
        }
    }
    static float trail(Level level,Vec3 p,Direction face,double limit) {
        float length=0;
        for(float y=.04f;y<=Math.min(1.5,limit);y+=.0625f) {
            Vec3 test=p.add(0,-y,0);
            if(!supported(level,test,face)||supported(level,test.add(face.getUnitVec3().scale(.03)),Direction.UP))break;
            length=y;
        }
        return length;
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
                var profile=BloodSurfaceMaterial.at(level,lip,side);
                float width=(float)Math.min(edge.room()*.85,(.028+Math.min(.085,edge.overflow()*.35))*profile.runoff);
                double length=.008;
                double limit=Math.min(3,(.35+edge.overflow()*7+pool.size())*profile.runoff);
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
            if (age>LIFETIME) {it.remove();continue;}
            boolean check=(m.id()+now)%20==0;
            boolean wet=m.kind()==POOL && age<=450 && (m.id()+now)%6==0 && probes<24;
            if(!check && !wet)continue;
            var normal=m.face().getUnitVec3().scale(.025);
            if(!level.hasChunkAt(BlockPos.containing(m.point().add(normal)))
                    || !level.hasChunkAt(BlockPos.containing(m.point().subtract(normal))))continue;
            var profile=BloodSurfaceMaterial.at(level,m.point(),m.face());
            if (check && (age>profile.lifetime(LIFETIME) || !supported(level,m.point(),m.face()))) {it.remove();continue;}
            if(!wet || age>profile.wetTicks)continue;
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
            add(new Mark(serial.getAsInt(),hit.getLocation(),Direction.UP,footprint(BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()).getPath(),s.left),
                    size,yaw,now,s.remaining--*32,s.rgb));
        }
    }
    static int footprint(String type,boolean left) {
        return switch(type) {
            case "wolf","cat","fox","ocelot","panda","polar_bear","rabbit" -> PAW;
            case "cow","mooshroom","horse","donkey","mule","sheep","goat","camel","pig","llama","trader_llama" -> HOOF;
            default -> left?LEFT:RIGHT;
        };
    }
    private static final class Steps {
        Vec3 last;
        boolean left;
        long wet;
        int remaining, rgb;
        Steps(Vec3 last) { this.last=last; }
    }
}
