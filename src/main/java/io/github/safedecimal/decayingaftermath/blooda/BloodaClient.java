package io.github.safedecimal.decayingaftermath.blooda;

import io.github.safedecimal.decayingaftermath.anatomy.Anatomy;
import io.github.safedecimal.decayingaftermath.anatomy.Segment;
import io.github.safedecimal.decayingaftermath.medical.BodyPart;
import io.github.safedecimal.decayingaftermath.medical.LimbState;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.world.entity.player.Player;
import org.joml.Quaternionf;
import io.github.safedecimal.decayingaftermath.ragdola.RagBody;
import io.github.safedecimal.decayingaftermath.ragdola.RagClient;
import io.github.safedecimal.decayingaftermath.ragdola.RagWorld;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelExtractionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.LevelRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;
import java.util.*;
import static io.github.safedecimal.decayingaftermath.blooda.BloodDelta.*;

/** Small droplets never enter the entity manager. Only the extracted mesh reaches the render thread. */
public final class BloodaClient {
    private BloodaClient() {}
    private static final RenderStateDataKey<BloodMesh> MESH=RenderStateDataKey.create();
    private record Skin(List<Wound> wounds,List<SurfaceFlow.Spot> film,long time,int bits) {}
    private static final Skin EMPTY=new Skin(List.of(),List.of(),0,0);
    private record Gear(int head,int chest,int legs) {
        int pigment(BodyPart part) {return part==BodyPart.HEAD?head:part.isLeg()?legs:chest;}
    }
    private static final RenderStateDataKey<Gear> GEAR=RenderStateDataKey.create();
    private static final RenderStateDataKey<Skin> SKIN=RenderStateDataKey.create();
    private static final int MAX_DROPS=Blooda.limit("maxDrops",160,16,512);
    private static final int MAX_STAINS=Blooda.limit("maxStains",256,16,1024);
    private static final Map<Integer,Subject> subjects=new HashMap<>();
    private static final Map<Integer,Subject> avatars=new HashMap<>();
    private static final Map<Integer,Subject> dead=new HashMap<>();
    private static final Map<Integer,SurfaceFlow> films=new HashMap<>();
    private static final Map<Integer,Mark> marks=new HashMap<>();
    private static final ArrayDeque<Mark> splats=new ArrayDeque<>();
    private static final ArrayList<Drop> drops=new ArrayList<>();
    private static final ArrayDeque<Drop> recycled=new ArrayDeque<>();
    private static ClientLevel world;
    private static int effects,markTicks=1200;

    public static void register() {
        BloodPalette.register();
        ClientPlayNetworking.registerGlobalReceiver(TYPE,(delta,ctx)->{
            var client=ctx.client();
            client.execute(()->{
                if (client.level==null || !client.level.dimension().identifier().equals(delta.dimension())) return;
                enter(client.level);
                markTicks=delta.markTicks();
                for (int id:delta.gone()) { forget(id); marks.remove(id); films.remove(id); }
                for (var s:delta.wounds()) {
                    forget(s.id());
                    subjects.put(s.id(),s);
                    (s.corpse()?dead:avatars).put(s.entity(),s);
                }
                for (var m:delta.marks()) marks.put(m.id(),m);
                for (var b:delta.bursts()) burst(b);
            });
        });
        ClientPlayConnectionEvents.DISCONNECT.register((handler,client)->enter(null));
        ClientTickEvents.END_CLIENT_TICK.register(client->{
            enter(client.level);
            if (world!=null && !client.isPaused()) tick();
        });
        LevelExtractionEvents.END_EXTRACTION.register(ctx->extract(ctx.level(),ctx.levelState()));
        LevelRenderEvents.COLLECT_SUBMITS.register(ctx->{
            var mesh=ctx.levelState().getData(MESH);
            if (mesh!=null) ctx.submitNodeCollector().submitCustomGeometry(ctx.poseStack(),RenderTypes.debugQuads(),mesh);
        });
    }
    private static void forget(int id) {
        var old=subjects.remove(id);
        if (old!=null) (old.corpse()?dead:avatars).remove(old.entity(),old);
    }

    public static void extractSkin(LivingEntity player,AvatarRenderState state) {
        state.setData(GEAR,new Gear(BloodGear.color(player.getItemBySlot(BloodGear.slot(BodyPart.HEAD))),
                BloodGear.color(player.getItemBySlot(BloodGear.slot(BodyPart.TORSO))),
                BloodGear.color(player.getItemBySlot(BloodGear.slot(BodyPart.LEFT_LEG)))));
        var s=avatars.get(player.getId());
        if (s==null || !s.owner().equals(player.getUUID())) { state.setData(SKIN,EMPTY);return; }
        int mask=0;
        for (var w:s.lesions()) mask|=1<<w.part().ordinal();
        var film=films.get(s.id());
        var spots=film==null ? List.<SurfaceFlow.Spot>of() : film.snapshot();
        for (var spot:spots) mask|=1<<spot.part().ordinal();
        state.setData(SKIN,new Skin(s.lesions(),spots,player.level().getGameTime(),mask));
    }
    public static boolean hasSkin(AvatarRenderState state,BodyPart part) {
        var skin=state.getData(SKIN);
        var gear=state.getData(GEAR);
        return gear!=null && gear.pigment(part)>=0 || skin!=null && (skin.bits() & (1<<part.ordinal()))!=0;
    }

    /** In the inventory and on animated players use the renderer's actual bone matrices. */
    public static boolean drawSkin(AvatarRenderState state,BodyPart part,boolean slim,LimbState limb,
            PoseStack matrices,SubmitNodeCollector out) {
        var skin=state.getData(SKIN);
        if (skin==null) return false;
        BloodMesh mesh=null;
        var gear=state.getData(GEAR);
        if(gear!=null && gear.pigment(part)>=0 && !part.isArm()) {
            mesh=new BloodMesh(Vec3.ZERO,null);
            mesh.armour(part,gear.pigment(part));
        }
        boolean located=false;
        for (var w:skin.wounds()) {
            if (w.part()!=part) continue;
            located=true;
            if (w.dressing()>0) continue;
            // Complete limb losses already have a shoulder/hip cap on MedicalBodyVoxelLayer.
            if (w.kind()==STUMP && w.bone().endsWith("torso") && part.isLimb()) continue;
            var seg=skinSegment(w.bone(),part,slim,limb);
            if (seg==null) continue;
            if (mesh==null) mesh=new BloodMesh(Vec3.ZERO,null);
            mesh.wound(seg,w,true,skin.time(),1);
        }
        if (!skin.film().isEmpty()) {
            Map<String,Segment> attached=new HashMap<>();
            for (var spot:skin.film()) {
                if (spot.part()!=part) continue;
                var segment=attached.computeIfAbsent(spot.bone(),name->skinSegment(name,part,slim,limb));
                if (segment==null) continue;
                if (mesh==null) mesh=new BloodMesh(Vec3.ZERO,null);
                mesh.film(segment,spot,true,skin.time(),1);
            }
        }
        if (mesh!=null && !mesh.empty()) out.submitCustomGeometry(matrices,RenderTypes.debugQuads(),mesh);
        return located;
    }
    private static Segment skinSegment(String name,BodyPart part,boolean slim,LimbState limb) {
            boolean end=name.endsWith("hand") || name.endsWith("foot");
            boolean distal=end || name.endsWith("lower_arm") || name.endsWith("shin");
            if (part.isLimb() && limb.retained()<(end?3:distal?2:1)) return null;
            double halfY=(part==BodyPart.HEAD?4:end?1:distal?2:3)/16.;
            double halfX=(part==BodyPart.HEAD || part==BodyPart.TORSO?4:part.isArm()&&slim?1.5:2)/16.;
            double halfZ=part==BodyPart.HEAD?.25:.125;
            double y=switch(part) {
                case HEAD -> -4;
                case TORSO -> name.equals("upper_torso")?3:9;
                default -> (end?11:distal?8:3)-(part.isArm()?2:0);
            };
            var rot=new Quaternionf();
            var centre=new Vec3(0,y/16.,0);
            if (distal && (limb.fractures()&LimbState.JOINT)!=0) {
                float sign=part==BodyPart.LEFT_ARM || part==BodyPart.RIGHT_LEG ? -1:1;
                rot.rotateZ(sign*.18f).rotateX(part.isArm()?-.85f:.75f);
                double hinge=(part.isArm()?4:6)/16.;
                var shift=rot.transform(new org.joml.Vector3f(0,(float)(centre.y-hinge),0));
                centre=new Vec3(shift.x,hinge+shift.y,shift.z);
            }
            // MedicalBodyVoxelLayer has already translated from the shoulder to the arm centre.
            return new Segment(name,part,-1,centre,new Vec3(halfX,halfY,halfZ),rot.rotateX((float)Math.PI));
    }
    private static void enter(ClientLevel level) {
        if (world==level) return;
        world=level;
        subjects.clear(); avatars.clear(); dead.clear(); films.clear(); marks.clear(); splats.clear(); drops.clear(); effects=0;
    }
    private static void burst(Burst b) {
        var r=world.getRandom();
        ParticleOptions debris=switch(b.material()) {
            case "slime" -> ParticleTypes.ITEM_SLIME;
            case "metal" -> ParticleTypes.ELECTRIC_SPARK;
            case "magma" -> ParticleTypes.FLAME;
            case "bone" -> new BlockParticleOption(ParticleTypes.BLOCK,Blocks.BONE_BLOCK.defaultBlockState());
            case "stone" -> new BlockParticleOption(ParticleTypes.BLOCK,Blocks.STONE.defaultBlockState());
            default -> null;
        };
        int count=debris==null ? Math.max(1,b.intensity()/2) : 3+b.intensity()/2;
        for (int i=0;i<count && effects<64;i++,effects++) {
            var p=b.point();
            var v=b.normal().scale(.065+r.nextDouble()*.27).add((r.nextDouble()-.5)*.23,
                    r.nextDouble()*.21-.04,(r.nextDouble()-.5)*.23);
            if (debris!=null) world.addParticle(debris,p.x,p.y,p.z,v.x,v.y,v.z);
            else {
                // Fine spray has a wider cone and loses momentum much faster than the jet.
                boolean mist=i%3==2;
                if(mist)v=v.add((r.nextDouble()-.5)*.24,r.nextDouble()*.1,(r.nextDouble()-.5)*.24);
                emit(p,v,b.rgb(),mist);
            }
        }
    }
    private static final class Drop { Vec3 at,prev,velocity; int age,rgb; float radius; }
    private static void emit(Vec3 p,Vec3 v,int rgb) { emit(p,v,rgb,false); }
    private static void emit(Vec3 p,Vec3 v,int rgb,boolean mist) {
        if (drops.size()>=MAX_DROPS) return;
        Drop d=recycled.isEmpty()?new Drop():recycled.pop();
        float thickness=world.getRandom().nextFloat();
        d.prev=d.at=p; d.velocity=v; d.age=0; d.radius=mist?.004f+thickness*.004f:.009f+thickness*.016f;
        // Sample once. The stain inherits the drop's tint when it lands.
        d.rgb=BloodColor.vary(rgb,thickness);
        drops.add(d);
    }
    private static LivingEntity live(Subject s) {
        if (world.getEntity(s.entity()) instanceof LivingEntity e && s.owner().equals(e.getUUID()) && e.isAlive()
                && !e.isInvisible()) return e;
        return null;
    }
    private static void land(Drop d,BlockHitResult hit,long now) {
        var point=hit.getLocation();
        var face=hit.getDirection();
        var profile=BloodSurfaceMaterial.of(world.getBlockState(hit.getBlockPos()));
        if(profile==BloodSurfaceMaterial.LAVA) {
            for(int j=0;j<3 && effects<64;j++,effects++) {
                var r=world.getRandom();
                world.addParticle(ParticleTypes.SMOKE,point.x,point.y+.02,point.z,
                        (r.nextDouble()-.5)*.038,.036+r.nextDouble()*.045,(r.nextDouble()-.5)*.038);
            }
            return;
        }
        if(splats.size()>=MAX_STAINS)splats.removeFirst();
        int id=world.getRandom().nextInt();
        if(profile==BloodSurfaceMaterial.WATER) {
            splats.add(new Mark(id,point,face,CLOUD,d.radius*3,0,now,128,d.rgb));
            return;
        }
        float radius=d.radius*2.7f*profile.spread;
        boolean streak=face.getAxis().isHorizontal() && d.radius>.016f;
        float reach=streak?BloodFloor.trail(world,point,face,d.radius*16*profile.runoff):0;
        splats.add(new Mark(id,point,face,streak?SIDE:STAIN,radius,reach,now,230,d.rgb));
    }
    private static void tick() {
        long now=world.getGameTime();
        effects=0;
        for(var m:marks.values()){
            long age=now-m.touched();
            if(age>=130 || (now+m.id())%9!=0 || drops.size()>=MAX_DROPS)continue;
            if(m.kind()==CEILING || m.kind()==SEEP) {
                if(age>=(m.kind()==SEEP?25:6) && BloodFloor.supported(world,m.point(),m.face()))
                    emit(m.point().add(0,-.018,0),new Vec3(0,-.045,0),m.rgb());
                continue;
            }
            if(m.kind()!=RUNOFF)continue;
            var profile=BloodSurfaceMaterial.at(world,m.point(),m.face());
            if(profile.reach(age)>=m.yaw() && BloodFloor.supported(world,m.point(),m.face())){
                Vec3 normal=m.face().getUnitVec3();
                emit(m.point().add(normal.scale(.018)).add(0,-m.yaw(),0),normal.scale(.005).add(0,-.045,0),m.rgb());
            }
        }
        splats.removeIf(m->m.kind()==CLOUD ? now-m.touched()>=32 : now-m.touched()>500 || (now+m.id())%20==0 && !BloodFloor.supported(world,m.point(),m.face()));
        for (int i=drops.size()-1;i>=0;i--) {
            Drop d=drops.get(i); d.prev=d.at; d.at=d.at.add(d.velocity);
            boolean mist=d.radius<.009f;
            d.velocity=mist?d.velocity.scale(.82).add(0,-.011,0):d.velocity.scale(.96).add(0,-.027,0);
            boolean remove=++d.age>(mist?16:32) || !world.hasChunkAt(BlockPos.containing(d.at));
            var hit=remove?null:BloodFloor.contact(world,d.prev,d.at);
            if(hit!=null) {land(d,hit,now);remove=true;}
            if (remove) {recycled.push(d); drops.set(i,drops.getLast()); drops.removeLast();}
        }
        var player=Minecraft.getInstance().player;
        if (player==null) return;
        films.values().removeIf(f->f.stale(now));
        for (var subject:avatars.values()) {
            var entity=live(subject);
            if (entity!=null && !entity.isInWater() && entity.position().distanceToSqr(player.position())<34*34)
                drip(subject,entity,RagWorld.live(entity),now);
        }
        if (!dead.isEmpty()) for (var b:RagWorld.bodies(world)) {
            var subject=dead.get(b.id());
            if (subject!=null && b.owner().equals(subject.owner()) && b.bounds().getCenter().distanceToSqr(player.position())<34*34)
                drip(subject,null,b,now);
        }
    }
    private static void drip(Subject subject,LivingEntity entity,RagBody body,long now) {
        var film=films.get(subject.id());
        List<Segment> pose=null;
        var random=world.getRandom();
        for (var w:subject.lesions()) {
            if (w.pressure()==0) continue;
            long age=now-w.born();
            int count=BloodFlow.drops(w.stream(),w.pressure(),subject.bpm(),age);
            if (count==0) continue;
            if (pose==null) pose=body==null ? Anatomy.rest(entity,1) : body.visiblePose();
            var s=Blooda.find(pose,w);
            if (s==null) continue;
            Vec3 n=w.normal(s),p=w.point(s);
            if (w.dressing()==0 && (w.stream()!=ARTERY || age%3==0 || film==null)) {
                if (film==null && films.size()<96) {
                    film=new SurfaceFlow();
                    films.put(subject.id(),film);
                }
                if (film!=null) film.start(s,w,now);
            }
            boolean jet=w.stream()==ARTERY && subject.bpm()>0 && count>1;
            for (int i=0;i<count && drops.size()<MAX_DROPS;i++) {
                double spread=jet?.095:.017;
                double speed=jet ? (.145+w.pressure()*.010)*(.7+random.nextDouble()*.46) : .012;
                Vec3 velocity=n.scale(speed).add((random.nextDouble()-.5)*spread,
                        jet?.035+random.nextDouble()*.06:-.027,(random.nextDouble()-.5)*spread);
                emit(p.add(n.scale(.024)),velocity,w.rgb());
            }
        }
        if (film!=null) {
            if (pose==null && film.moving()) pose=body==null ? Anatomy.rest(entity,1) : body.visiblePose();
            film.tick(pose==null ? List.of() : pose,now,BloodaClient::emit);
        }
    }
    private static void extract(ClientLevel level,LevelRenderState state) {
        if (world!=level || subjects.isEmpty() && marks.isEmpty() && splats.isEmpty() && drops.isEmpty()) return;
        var cam=state.cameraRenderState;
        var mesh=new BloodMesh(cam.pos,cam.cullFrustum);
        long now=level.getGameTime();
        float partial=state.worldPartialTicks;
        for (Subject subject:avatars.values()) {
            var entity=live(subject);
            if (entity==null || entity instanceof Player || RagWorld.live(entity)!=null ||
                    !mesh.visible(entity.getBoundingBox().inflate(1))) continue;
            draw(mesh,subject,Anatomy.rest(entity,partial),false,now,1,false);
        }
        // RAgDOLA has already interpolated and culled its poses for this frame.
        if (!RagWorld.bodies(level).isEmpty() && !subjects.isEmpty()) {
            var byLook=new IdentityHashMap<RagBody.Appearance,Subject>();
            for (var b:RagWorld.bodies(level)) {
                var subject=b.dead()?dead.get(b.id()):avatars.get(b.appearance().entity());
                if (subject!=null && subject.owner().equals(b.owner())) byLook.put(b.appearance(),subject);
            }
            for (var entity:state.entityRenderStates) {
                var frame=entity.getData(RagClient.DRAW);
                if (frame==null) continue;
                var subject=byLook.get(frame.look());
                if (subject!=null) draw(mesh,subject,frame.pose(),frame.look().player(),now,frame.fade(),frame.hideHead());
            }
        }
        for (Mark m:marks.values()) mesh.mark(m,now,markTicks);
        for (Mark m:splats) mesh.mark(m,now,500);
        for (Drop d:drops) mesh.drop(d.prev.lerp(d.at,partial),d.radius,d.rgb);
        if (!mesh.empty()) state.setData(MESH,mesh);
    }
    private static void draw(BloodMesh mesh,Subject subject,List<Segment> pose,boolean player,long now,float opacity,boolean hideHead) {
        for (var w:subject.lesions()) {
            if (w.dressing()>0 || hideHead && w.part()==BodyPart.HEAD) continue;
            var s=Blooda.find(pose,w);
            if (s!=null) mesh.wound(s,w,player,now,opacity);
        }
        var film=films.get(subject.id());
        if (film==null) return;
        for (var spot:film.snapshot()) {
            if (hideHead && spot.part()==BodyPart.HEAD) continue;
            for (var s:pose) if (s.name().equals(spot.bone())) {
                mesh.film(s,spot,player,now,opacity);
                break;
            }
        }
    }
}
