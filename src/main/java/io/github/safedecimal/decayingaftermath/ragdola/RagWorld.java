package io.github.safedecimal.decayingaftermath.ragdola;

import io.github.safedecimal.decayingaftermath.anatomy.*;
import io.github.safedecimal.decayingaftermath.blooda.Blooda;
import io.github.safedecimal.decayingaftermath.compat.MedicalCollapsePolicy;
import io.github.safedecimal.decayingaftermath.compat.MedicalVisualNetwork;
import io.github.safedecimal.decayingaftermath.medical.*;
import io.github.safedecimal.decayingaftermath.server.*;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import net.fabricmc.fabric.api.event.lifecycle.v1.*;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.networking.v1.*;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.*;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.level.*;
import net.minecraft.world.phys.*;

/** All simulation is server-owned. Level keys keep client and integrated server states isolated. */
public final class RagWorld {
    private static final Map<Level,RagWorld> WORLDS=new ConcurrentHashMap<>();
    private final Map<Integer,RagBody> byId=new LinkedHashMap<>();
    private final Map<UUID,RagBody> live=new HashMap<>();
    private final Map<UUID,Long> lastPunch=new HashMap<>();
    private final Map<UUID,Grab> grabs=new HashMap<>();
    private record Grab(RagBody body, int segment, Vec3 local, double distance, long until) {}
    private final Map<UUID,Long> lastGrab=new HashMap<>();
    private static int serial;
    private int stride;
    private RagWorld(){}
    private static RagWorld get(Level world){return WORLDS.computeIfAbsent(world,k->new RagWorld());}
    public static Collection<RagBody> bodies(Level world){
        RagWorld w=WORLDS.get(world);return w==null?List.of():w.byId.values();
    }
    public static RagBody live(LivingEntity entity){
        if(entity==null||entity.level()==null)return null;
        var world=WORLDS.get(entity.level());
        return world==null?null:world.live.get(entity.getUUID());
    }
    public static List<Segment> pose(LivingEntity entity){
        var body=live(entity);return body==null?List.of():body.segments();
    }
    static void clear(Level world) {
        if(world==null)return;
        RagSpace.clear(world);WORLDS.remove(world);
    }

    // Clients send an intent only. Neither position, target, nor impulse is client supplied.
    record Intent(int action) implements CustomPacketPayload {
        static final int PUNCH=0, STAND=1, GRAB=2, RELEASE=3, HOLD=4;
        static final Type<Intent> TYPE=new Type<>(Identifier.fromNamespaceAndPath("abjection","ragdola_action"));
        static final StreamCodec<RegistryFriendlyByteBuf,Intent> CODEC=CustomPacketPayload.codec(
                (v,b)->b.writeVarInt(v.action()),b->new Intent(b.readVarInt()));
        @Override public Type<Intent> type(){return TYPE;}
    }
    public static void register(){
        PayloadTypeRegistry.clientboundPlay().register(RagFrame.TYPE,RagFrame.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(Intent.TYPE,Intent.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(Intent.TYPE,(event,ctx)->ctx.server().execute(()->{
            ServerPlayer p=ctx.player();
            if(!p.isAlive()||p.isSpectator())return;
            var world=get(p.level());
            switch(event.action()) {
                case Intent.PUNCH -> world.punch(p);
                case Intent.STAND -> stand(p);
                case Intent.GRAB -> world.grab(p);
                case Intent.RELEASE -> world.grabs.remove(p.getUUID());
                case Intent.HOLD -> world.hold(p);
                default -> { }
            }
        }));
        ServerLivingEntityEvents.AFTER_DEATH.register((e,source)->{
            if(e instanceof Mob)death(e,source);
        });
        ServerTickEvents.END_SERVER_TICK.register(server->{
            for(var level:server.getAllLevels()){
                var w=WORLDS.get(level);
                if(w!=null)w.tick(level);
            }
        });
        ServerLevelEvents.UNLOAD.register((server,level)->clear(level));
        ServerLifecycleEvents.SERVER_STOPPED.register(server->{
            for(var world:List.copyOf(WORLDS.keySet()))if(!world.isClientSide())clear(world);
        });
        ServerPlayConnectionEvents.DISCONNECT.register((handler,server)->{
            UUID uuid=handler.player.getUUID();
            for(ServerLevel level:server.getAllLevels()){
                var w=WORLDS.get(level);
                if(w==null)continue;
                w.lastPunch.remove(uuid);
                w.lastGrab.remove(uuid);
                w.grabs.remove(uuid);
                for(var b:w.byId.values())b.watchers.remove(uuid);
            }
        });
    }
    public static int fall(ServerPlayer player) {
        if(!player.isAlive()||player.isSpectator()||player.isSleeping()||player.isPassenger()||
                !ServerMedicalSystem.canAct(player)||live(player)!=null)return 0;
        var w=get(player.level());
        w.spawn(player,false,null).manual=true;
        player.stopUsingItem();player.setSprinting(false);
        return 1;
    }
    public static void medical(ServerPlayer p,BodySnapshot snapshot){
        if(!p.isAlive()||snapshot.mode()==BodySnapshot.Mode.DEAD)return;
        var b=live(p);
        boolean down=MedicalCollapsePolicy.posture(snapshot,true,p.isSleeping(),p.isCreative()||p.isSpectator())
                ==MedicalCollapsePolicy.Posture.COLLAPSED;
        if(down&&b==null) {
            if(p.isPassenger())p.stopRiding();
            get(p.level()).spawn(p,false,null);
        } else if(b!=null){
            if(p.isSpectator()||p.isSleeping()){release(p);return;}
            if(down)b.manual=false;
            if(!down&&!b.manual){stand(p);return;}
            var flags=MedicalVisualNetwork.flagsFor(snapshot);
            if(!flags.equals(b.look.care())){
                for(int i=0;i<flags.size();i++){
                    var old=io.github.safedecimal.decayingaftermath.compat.MedicalVisualPayload.limb(b.look.care().get(i));
                    var next=io.github.safedecimal.decayingaftermath.compat.MedicalVisualPayload.limb(flags.get(i));
                    if(old.retained()!=next.retained()){
                        var positions=b.segments();
                        boolean manual=b.manual;
                        release(p);
                        get(p.level()).spawn(p,false,positions).manual=manual;
                        return;
                    }
                }
                b.updateAppearance(RagBody.Appearance.capture(p,false));
            }
        }
    }
    public static void release(ServerPlayer player) {
        var b=live(player);
        if(b!=null){
            get(player.level()).retire(player.level(),b);
            player.refreshDimensions();
        }
    }
    private static void stand(ServerPlayer p) {
        RagBody b=live(p);
        if(b==null||!p.isAlive()||p.isSpectator()||ServerAftermathSystem.active(p))return;
        if(!b.physics.supported()&&!p.isInWater()&&!p.isCreative())return;
        var state=ServerMedicalSystem.get(p).snapshot();
        if(!p.isCreative()&&(MedicalCollapsePolicy.cannotWalk(state)||state.voluntarySleeping()
                ||state.mode()==BodySnapshot.Mode.DEAD))return;
        var root=b.segments().getFirst().center();
        var feet=new Vec3(root.x,b.bounds().minY+.015,root.z);
        // No teleport through a wall or ceiling to leave a confined space.
        for(double height:new double[]{0,.125,.25,.5}) {
            Vec3 pos=feet.add(0,height,0);
            AABB target=p.getDimensions(Pose.STANDING).makeBoundingBox(pos);
            if(!p.level().isLoaded(BlockPos.containing(pos))||!p.level().noCollision(p,target))continue;
            if(RagSpace.near(p.level(),target).stream().anyMatch(other->other!=b&&
                    other.segments().stream().anyMatch(part->target.intersects(part.bounds()))))continue;
            release(p);p.setPose(Pose.STANDING);
            p.connection.teleport(pos.x,pos.y,pos.z,p.getYRot(),p.getXRot());
            return;
        }
    }
    public static void death(LivingEntity e,DamageSource source) {
        if(!(e.level() instanceof ServerLevel level))return;
        var w=get(level);
        for(var old:w.byId.values())if(old.dead()&&old.look.entity()==e.getId()&&old.owner().equals(e.getUUID())
                &&level.getGameTime()-old.born<3)return;
        var live=live(e);
        if(live!=null)w.retire(level,live);
        Vec3 velocity=e.getDeltaMovement();
        Vec3 origin=source.getSourcePosition();
        boolean blast=source.is(DamageTypeTags.IS_EXPLOSION);
        if(origin!=null && !blast){
            // Vanilla may already have applied knockback to the whole entity before die().
            // Keep downward momentum, but don't launch every bone with a full melee impulse.
            double speed=velocity.horizontalDistance();
            double scale=speed>.16?.16/speed:1;
            velocity=new Vec3(velocity.x*scale,Math.min(velocity.y,.09),velocity.z*scale);
        }
        var b=w.spawn(e,true,live==null?null:live.segments(),velocity);
        if(e instanceof Mob) b.physics.collapseQuadruped(origin,e.getUUID().hashCode());
        Blooda.death(e,b);
        if(origin!=null && velocity.horizontalDistanceSqr()<.001){
            Vec3 at=b.bounds().getCenter();
            if(blast)b.physics.impulse(at,at.subtract(origin).normalize().scale(.18).add(0,.065,0));
            else b.physics.strike(at,at.subtract(origin),.12);
        }
    }
    public static void endDeath(ServerPlayer p,int entityId) {
        for(ServerLevel level:p.level().getServer().getAllLevels()) {
            for(var b:bodies(level))if(b.dead()&&b.owner().equals(p.getUUID())&&b.look.entity()==entityId)
                b.expires=level.getGameTime()+1;
        }
    }
    private RagBody spawn(LivingEntity entity,boolean dead,List<Segment> prior){
        return spawn(entity,dead,prior,entity.getDeltaMovement());
    }
    private RagBody spawn(LivingEntity entity,boolean dead,List<Segment> prior,Vec3 velocity){
        ServerLevel world=(ServerLevel)entity.level();long now=world.getGameTime();
        List<Segment> pose=Anatomy.rest(entity);
        if(prior!=null){
            Map<String,Segment> old=new HashMap<>();
            for(var s:prior)old.put(s.name(),s);
            pose=pose.stream().map(s->{
                var a=old.get(s.name());
                return a==null?s:s.moved(a.center(),a.rotation());
            }).toList();
        }
        var cfg=SurvivalConfig.get();
        boolean player=entity instanceof ServerPlayer;
        int ttl=player?cfg.deathAftermathSeconds*20:cfg.ragdollMobSeconds*20;
        var b=new RagBody(++serial,RagBody.Appearance.capture(entity,dead),
                new RagPhysics(pose,velocity,Anatomy.mass(entity)),now,dead?now+ttl:Long.MAX_VALUE);
        if(prior==null)b.physics.placeAt(entity.getY());
        b.peakY=b.bounds().minY+Math.max(0,entity.fallDistance);
        if(!player)limitRemains(entity,world,now);
        byId.put(b.id(),b);
        if(!dead)live.put(b.owner(),b);
        return b;
    }

    /** A detached chain participates in normal contact, dragging, sleep and expiry. It has no
     * inventory and never enters the live map or the vanilla death/loot path. */
    public static RagBody fragment(LivingEntity entity,List<Segment> chain,Vec3 point,Vec3 direction) {
        var level=(ServerLevel)entity.level();
        var world=get(level);
        long now=level.getGameTime();
        world.limitRemains(entity,level,now);
        Vec3 impulse=direction.normalize().scale(.092).add(0,.065,0);
        var physics=new RagPhysics(chain,entity.getDeltaMovement().scale(.55).add(impulse),.55);
        var fragment=new RagBody(++serial,RagBody.Appearance.fragmentOf(entity),physics,now,
                now+Math.min(120,SurvivalConfig.get().ragdollMobSeconds)*20L);
        physics.impulse(point,impulse.scale(.65));
        world.byId.put(fragment.id(),fragment);
        return fragment;
    }

    private void limitRemains(LivingEntity entity,ServerLevel world,long now) {
            var cfg=SurvivalConfig.get();
            long chunk=entity.chunkPosition().pack();
            int here=0,total=0;RagBody first=null,local=null;
            for(var other:byId.values()){
                if(other.look.player()&&!other.look.fragment()||other.expires<=now+14)continue;
                if(first==null)first=other;
                total++;
                if(ChunkPos.pack(BlockPos.containing(other.bounds().getCenter()))==chunk){
                    if(local==null)local=other;
                    here++;
                }
            }
            RagBody oldest=here>=cfg.ragdollPerChunk?local:total>=cfg.ragdollPerLevel?first:null;
            if(oldest!=null)oldest.expires=now+14;
            // Bound even a single-tick farm burst, including the short fade queue.
            if(byId.size()>cfg.ragdollPerLevel+world.players().size()+12) {
                for(var old:byId.values())if(!old.look.player()||old.look.fragment()){retire(world,old);break;}
            }
    }

    public static void hurt(LivingEntity e,DamageSource source,float amount) {
        if(!(amount>0)||!Float.isFinite(amount))return;
        Blooda.hurt(e,source,amount);
        RagBody b=live(e);
        if(b==null||source.getSourcePosition()==null||source.is(DamageTypeTags.IS_EXPLOSION))return;
        Vec3 point=Anatomy.impact(e,source).point();
        b.physics.strike(point,point.subtract(source.getSourcePosition()),.065+amount*.009);
    }
    private void punch(ServerPlayer p){
        long now=p.level().getGameTime();
        if(now-lastPunch.getOrDefault(p.getUUID(),-100L)<5||!ServerMedicalSystem.canAct(p)
                ||!ServerMedicalSystem.canGrip(p,net.minecraft.world.InteractionHand.MAIN_HAND))return;
        lastPunch.put(p.getUUID(),now);
        Vec3 eye=p.getEyePosition(),direction=p.getLookAngle(),end=eye.add(direction.scale(p.entityInteractionRange()));
        var wall=p.level().clip(new ClipContext(eye,end,ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,p));
        Vec3 ray=wall.getLocation().subtract(eye);
        double best=1;RagBody target=null;
        for(var b:RagSpace.near(p.level(),new AABB(eye,eye.add(ray)).inflate(.01)))if(b.dead())
            for(var s:b.segments()){
                double hit=s.intersect(eye,ray,best);
                if(hit<best){target=b;best=hit;}
            }
        if(target!=null) {
            target.physics.strike(eye.add(ray.scale(best)),direction,.115);
            var hit=Anatomy.clip(target.segments(),eye,eye.add(ray));
            if (hit!=null) Blooda.cutCorpse(p,target,hit);
        }
    }
    private static boolean canDrag(ServerPlayer p) {
        return p.isAlive()&&!p.isSpectator()&&!p.isPassenger()&&!p.isSleeping()&&live(p)==null
                &&ServerMedicalSystem.canAct(p)&&ServerMedicalSystem.canGrip(p,net.minecraft.world.InteractionHand.MAIN_HAND);
    }

    private void hold(ServerPlayer p) {
        UUID id=p.getUUID();
        Grab g=grabs.get(id);
        long now=p.level().getGameTime();
        if(g==null||!canDrag(p)||now>=g.body.expires||byId.get(g.body.id())!=g.body
                ||g.segment<0||g.segment>=g.body.segments().size()) {
            grabs.remove(id);
            return;
        }
        grabs.put(id,new Grab(g.body,g.segment,g.local,g.distance,now+16));
    }

    private void grab(ServerPlayer p) {
        UUID id=p.getUUID();
        long now=p.level().getGameTime();
        if(grabs.containsKey(id)||now-lastGrab.getOrDefault(id,-100L)<4||!canDrag(p))return;
        lastGrab.put(id,now);
        Vec3 eye=p.getEyePosition(),end=eye.add(p.getLookAngle().scale(p.entityInteractionRange()));
        Vec3 ray=p.level().clip(new ClipContext(eye,end,ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,p))
                .getLocation().subtract(eye);
        if(ray.lengthSqr()<1e-8)return;
        double best=1;
        Grab selected=null;
        for(var body:RagSpace.near(p.level(),new AABB(eye,eye.add(ray)).inflate(.01))) {
            if(!body.dead()||byId.get(body.id())!=body||body.expires<=now)continue;
            var parts=body.segments();
            for(int i=0;i<parts.size();i++) {
                var s=parts.get(i);
                double at=s.intersect(eye,ray,best);
                if(at>=best)continue;
                best=at;
                var local=s.toLocal(eye.add(ray.scale(at)));
                selected=new Grab(body,i,local,Math.max(.4,ray.length()*at),now+16);
            }
        }
        if(selected==null)return;
        for(var current:grabs.values())if(current.body==selected.body)return;
        grabs.put(id,selected);
    }

    private void dragHeld(ServerLevel level,long now) {
        grabs.entrySet().removeIf(entry->{
            var g=entry.getValue();
            if(now>=g.until||now>=g.body.expires||byId.get(g.body.id())!=g.body
                    ||!(level.getEntity(entry.getKey()) instanceof ServerPlayer p)||!canDrag(p)
                    ||g.segment<0||g.segment>=g.body.segments().size())return true;
            Vec3 point=g.body.segments().get(g.segment).toWorld(g.local),eye=p.getEyePosition();
            double range=p.entityInteractionRange();
            if(eye.distanceToSqr(point)>(range+1)*(range+1)||!level.isLoaded(BlockPos.containing(point)))return true;
            var obstacle=level.clip(new ClipContext(eye,point,ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,p));
            if(obstacle.getType()!=HitResult.Type.MISS&&obstacle.getLocation().distanceToSqr(point)>.015)return true;
            Vec3 desired=eye.add(p.getLookAngle().scale(Math.min(g.distance,range)));
            var wall=level.clip(new ClipContext(eye,desired,ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,p));
            Vec3 target=wall.getType()==HitResult.Type.MISS?desired:wall.getLocation().lerp(eye,.06);
            g.body.physics.drag(g.segment,g.local,target);
            return false;
        });
    }

    public static void explosion(ServerExplosion blast){
        Vec3 at=blast.center();double r=blast.radius()*2;
        if(r<=0)return;
        for(var b:RagSpace.near(blast.level(),AABB.ofSize(at,r*2,r*2,r*2))){
            Vec3 p=b.bounds().getCenter(),delta=p.subtract(at);
            if(delta.length()>=r)continue;
            var clip=blast.level().clip(new ClipContext(at,p,ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,
                    net.minecraft.world.phys.shapes.CollisionContext.empty()));
            if(clip.getType()==HitResult.Type.MISS)b.physics.impulse(p,delta.normalize().add(0,.35,0).scale(1.65*(1-delta.length()/r)));
        }
    }

    private void retire(ServerLevel level,RagBody b){
        byId.remove(b.id());live.remove(b.owner(),b);
        grabs.values().removeIf(g->g.body==b);
        for(var p:level.players())if(b.watchers.contains(p.getUUID()))forget(p,b);
        if(b.dead())Blooda.remove(level,b);
    }
    private static void forget(ServerPlayer p,RagBody b){
        if(ServerPlayNetworking.canSend(p,RagFrame.TYPE))
            ServerPlayNetworking.send(p,new RagFrame(p.level().dimension().identifier(),b.id(),0,p.level().getGameTime(),null,List.of()));
    }
    private void tick(ServerLevel level) {
        if(byId.isEmpty()){RagSpace.clear(level);return;}
        long now=level.getGameTime();
        var bodies=new ArrayList<>(byId.values());
        RagSpace.rebuild(level,bodies);
        dragHeld(level,now);
        int count=bodies.size();
        // Process every living player first, then nearby corpses, and distant ones last.
        // Rotate before the stable partition so a busy chunk cannot starve its later arrivals.
        Collections.rotate(bodies,-(stride%count));
        Set<Integer> close=new HashSet<>();
        for(var b:bodies){
            if(!b.dead())continue;
            for(var p:level.players())if(p.position().distanceToSqr(b.bounds().getCenter())<32*32){
                close.add(b.id());break;
            }
        }
        bodies.sort(Comparator.comparingInt(b->!b.dead()?0:close.contains(b.id())?1:2));
        long stop=System.nanoTime()+SurvivalConfig.get().ragdollBudgetMicros*1000L;
        stride=(stride+1)%count;
        // Never shed work on live players. Round-robin the corpse list when the world is busy.
        for(int i=0;i<count;i++){
            RagBody b=bodies.get(i);
            ServerPlayer player=null;
            if(!b.dead()){
                var owner=level.getEntity(b.owner());
                if(!(owner instanceof ServerPlayer p)||p.isSpectator()||p.isRemoved()||!p.isAlive()){
                    retire(level,b);continue;
                }
                player=p;
            }
            if(b.expires<=now||b.bounds().maxY<level.getMinY()-12){
                if(player!=null)player.hurtServer(level,player.damageSources().fellOutOfWorld(),Float.MAX_VALUE);
                if(byId.containsKey(b.id()))retire(level,b);
                continue;
            }
            boolean near=!b.dead()||close.contains(b.id());
            boolean busy=b.dead()&&System.nanoTime()>stop;
            if((!b.physics.sleeping()||(now+b.id())%10==0)&&(!busy||i==0||(now+b.id())%40==0)
                    &&level.isLoaded(BlockPos.containing(b.bounds().getCenter()))){
                b.physics.step(level,b,!near||busy);
                double speed=b.physics.takeImpactSpeed();
                if(speed>.32&&now-b.lastSound>6){
                    b.lastSound=now;
                    level.playSound(null,BlockPos.containing(b.bounds().getCenter()),MedicalInjurySounds.IMPACT,
                            SoundSource.PLAYERS,(float)Math.min(1,speed),.96f);
                }
            }
            if(player!=null) {
                follow(player,b);
                // Keep fall distance across /ragdoll. Resolve one landing through the normal medical path.
                double feet=b.bounds().minY;
                b.peakY=Math.max(b.peakY,feet);
                if(player.isInWater()||player.isInLava()||player.getAbilities().flying||
                        player.hasEffect(net.minecraft.world.effect.MobEffects.SLOW_FALLING))b.peakY=feet;
                player.setOnGround(b.physics.supported());
                if(b.physics.supported()){
                    double drop=b.peakY-feet;b.peakY=feet;
                    if(drop>3&&!player.isCreative()){
                        player.causeFallDamage(drop,1,player.damageSources().fall());
                        if(live(player)!=b)continue;
                    }
                }
                if((now+b.id())%10==0){
                    var look=RagBody.Appearance.capture(player,false);
                    if(look.mounts()!=b.look.mounts()||!look.equipment().keySet().equals(b.look.equipment().keySet())||
                            look.equipment().entrySet().stream().anyMatch(e->!net.minecraft.world.item.ItemStack.matches(
                                    e.getValue(),b.look.equipment().get(e.getKey())))){
                        b.updateAppearance(look);
                    }
                }
            }
            broadcast(level,b,now,near);
        }
    }
    static void follow(LivingEntity player,RagBody b) {
        var root=b.segments().getFirst().center();
        player.setPos(root.x,b.bounds().minY,root.z);
        player.setBoundingBox(b.segments().getFirst().bounds());
        player.setDeltaMovement(Vec3.ZERO);player.setSprinting(false);
        player.fallDistance=0;
    }
    private void broadcast(ServerLevel world,RagBody b,long now,boolean near) {
        int ttl=b.dead()?(int)(b.expires-now):Integer.MAX_VALUE;
        boolean heartbeat=(now+b.id())%80==0;
        // Send moving nearby bodies every tick. Distant corpses keep the low-bandwidth cadence.
        boolean send=ttl==14||heartbeat||b.lastSent!=b.segments()&&(near||now%4==0);
        RagFrame init=null,delta=null;
        var dim=world.dimension().identifier();
        for(var p:world.players()) {
            UUID viewer=p.getUUID();
            if(p.position().distanceToSqr(b.bounds().getCenter())>96*96||
                    !b.dead()&&world.getEntity(b.owner()) instanceof LivingEntity entity&&entity!=p&&entity.isInvisibleTo(p)){
                if(b.watchers.remove(viewer))forget(p,b);
                continue;
            }
            if(!ServerPlayNetworking.canSend(p,RagFrame.TYPE))continue;
            if(b.watchers.add(viewer)||heartbeat||b.lastSent==null){
                if(init==null)init=RagFrame.of(dim,b,ttl,now,true);
                ServerPlayNetworking.send(p,init);
            } else if(send){
                if(delta==null)delta=RagFrame.of(dim,b,ttl,now,false);
                if(!delta.changes().isEmpty()||ttl<=14)ServerPlayNetworking.send(p,delta);
            }
        }
        if(send||b.lastSent==null)b.lastSent=b.segments();
    }
    static void receive(Level world,RagFrame frame){
        if(world==null||!world.dimension().identifier().equals(frame.dimension()))return;
        var w=get(world);
        RagBody b=w.byId.get(frame.id());
        if(frame.ttl()<=0) {
            if(b!=null){w.byId.remove(b.id());w.live.remove(b.owner(),b);}
            return;
        }
        long now=world.getGameTime();
        boolean full=frame.look()!=null;
        if(full){
            if(frame.changes().isEmpty())return;
            if(b==null)b=new RagBody(frame.id(),frame.look(),null,now,now+frame.ttl());
        }
        if(b==null)return;
        b.expires=now+(b.dead()?frame.ttl():180);
        if(!full&&frame.changes().isEmpty())return;
        var parts=full?new ArrayList<Segment>():new ArrayList<>(b.segments());
        for(var c:frame.changes()) {
            if(full){
                int index=parts.size(), parent=c.value().parent();
                if(c.index()!=index || (index==0 ? parent!=-1 : parent<0 || parent>=index))return;
                parts.add(c.value());
            }
            else {
                if(c.index()>=parts.size())return;
                Segment old=parts.get(c.index());
                parts.set(c.index(),old.moved(c.value().center(),c.value().rotation()));
            }
        }
        b.receive(List.copyOf(parts),frame.tick(),now);
        if(full)b.updateAppearance(frame.look());
        w.byId.put(b.id(),b);
        if(!b.dead())w.live.put(b.owner(),b);
    }
    static void clientTick(Level level) {
        var w=WORLDS.get(level); if(w==null)return;
        w.byId.values().removeIf(b->{
            if(b.expires>level.getGameTime())return false;
            w.live.remove(b.owner(),b);
            return true;
        });
        RagSpace.rebuild(level,w.byId.values());
    }
}
