package io.github.safedecimal.decayingaftermath.blooda;

import io.github.safedecimal.decayingaftermath.anatomy.Anatomy;
import io.github.safedecimal.decayingaftermath.anatomy.Segment;
import io.github.safedecimal.decayingaftermath.medical.BodyPart;
import io.github.safedecimal.decayingaftermath.medical.BodySnapshot;
import io.github.safedecimal.decayingaftermath.ragdola.RagBody;
import io.github.safedecimal.decayingaftermath.server.ServerMedicalSystem;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLevelEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.Vec3;

import java.util.*;
import static io.github.safedecimal.decayingaftermath.blooda.BloodDelta.*;

/** BLooDA. Player blood belongs to BodyModel. Only mobs have a separate, lightweight clotting clock. */
public final class Blooda {
    private Blooda() {}
    private static final Map<ServerLevel,Field> LEVELS=new IdentityHashMap<>();
    static final int MAX_WOUNDS=limit("maxWounds",12,6,24);
    private static final BodyPart[] PARTS=BodyPart.values();
    private static final int RANGE=limit("range",48,16,96);
    static int limit(String key,int fallback,int min,int max) {
        return Math.clamp(Integer.getInteger("abjection.blooda."+key,fallback),min,max);
    }
    private static Field field(ServerLevel level) { return LEVELS.computeIfAbsent(level,Field::new); }

    public static void register() {
        PayloadTypeRegistry.clientboundPlay().register(TYPE,CODEC);
        ServerLevelEvents.UNLOAD.register((server,level)->LEVELS.remove(level));
        ServerEntityEvents.ENTITY_UNLOAD.register((entity,level)->{
            Field f=LEVELS.get(level);
            if (f==null) return;
            f.alive.remove(entity.getId());
            if (entity instanceof ServerPlayer p) f.viewers.remove(p);
        });
        ServerTickEvents.END_LEVEL_TICK.register(level->{
            Field f=LEVELS.get(level);
            if (f!=null) f.tick();
        });
    }

    public static void hurt(LivingEntity entity, DamageSource source, float damage) {
        if (!(entity.level() instanceof ServerLevel level) || !Float.isFinite(damage) || damage<=0
                || !(entity instanceof Mob || entity instanceof ServerPlayer)
                || source.is(DamageTypes.GENERIC_KILL) || source.is(DamageTypes.FELL_OUT_OF_WORLD)
                || source.is(DamageTypeTags.IS_DROWNING) || source.is(DamageTypes.IN_WALL)
                || source.is(DamageTypes.STARVE) || source.is(DamageTypes.MAGIC)
                || source.is(DamageTypes.WITHER) || source.is(DamageTypes.FREEZE)) return;
        Field f=field(level);
        if (entity==f.lossTarget && source==f.lossSource) return;
        var hit=Anatomy.impact(entity,source);
        Segment s=hit.segment();
        String material=Anatomy.material(entity);
        int size=Math.clamp(Math.round(4+damage*1.35f),5,24);
        boolean flesh="flesh".equals(material);
        int kind=injury(source,damage);
        long now=level.getGameTime();
        if (flesh) {
            Vec3 local=s.toLocal(hit.point()), h=s.half();
            Vec3 pos=new Vec3(ratio(local.x,h.x),ratio(local.y,h.y),ratio(local.z,h.z));
            Direction face=Direction.getApproximateNearest(s.unrotate(hit.normal()));
            // Death hooks may run inside the original damage call, before its post-mitigation callback.
            Track track=f.afterDeath(entity);
            if (track==null) track=f.track(entity);
            if (kind==BURN) track.list.removeIf(w->w.part()==s.part() && w.kind()==BURN);
            track.list.removeIf(w->w.part()==s.part() && w.bone().isEmpty());
            int stream=kind==BURN || kind==BRUISE ? 0 : size>=16 ? ARTERY : size>=9 ? VEIN : CAPILLARY;
            track.add(new Wound(s.name(),s.part(),pos,face,kind,size,stream,stream==0?0:size,0,now));
            if (entity instanceof ServerPlayer p) track.update(ServerMedicalSystem.get(p).snapshot(),now);
            else track.clot(now);
            if (track.list.isEmpty() || track.list.getLast().pressure()==0) return;
        } else if ("slime".equals(material)) {
            f.floor.deposit(hit.point(),size*.003f,SLIME,now);
        }
        if (f.sprays.size()<96 && !entity.isInvisible())
            f.sprays.add(new Burst(hit.point(),hit.normal(),material,size));
    }

    private static double ratio(double v,double h) { return Math.clamp(v/Math.max(.001,h),-1,1); }
    private static int injury(DamageSource source,float damage) {
        if (source.is(DamageTypeTags.IS_FIRE) || source.is(DamageTypes.LAVA)) return BURN;
        if (source.is(DamageTypeTags.IS_PROJECTILE)) return PUNCTURE;
        if (source.is(DamageTypeTags.IS_EXPLOSION) || source.is(DamageTypes.CACTUS)
                || source.is(DamageTypes.SWEET_BERRY_BUSH)) return CUT;
        if (source.getEntity() instanceof LivingEntity attacker) {
            var weapon=attacker.getMainHandItem();
            if (weapon.is(ItemTags.SWORDS) || weapon.is(ItemTags.AXES)) return CUT;
            switch(BuiltInRegistries.ENTITY_TYPE.getKey(attacker.getType()).getPath()) {
                case "cave_spider","bee","pufferfish": return PUNCTURE;
                case "zombie","husk","drowned","zombie_villager","zombified_piglin","wolf","spider",
                        "wither_skeleton","phantom","silverfish": return CUT;
            }
        }
        return damage>=4 || source.is(DamageTypeTags.IS_FALL) ? SCRAPE : BRUISE;
    }

    /** Reuses syncBody's existing snapshot. No extra physiology tick or second player health write. */
    public static void medical(ServerPlayer player, BodySnapshot snapshot) {
        var level=player.level();
        Field f=LEVELS.get(level);
        Track t=f==null?null:f.alive.get(player.getId());
        if (t==null) {
            if (snapshot.mode()==BodySnapshot.Mode.DEAD) return;
            for (BodyPart part : PARTS) {
                var p=snapshot.part(part);
                if (p.bleeding()>0 || p.openWound() || p.burn()>.05f) {t=field(level).track(player);break;}
            }
        }
        if (t!=null) t.update(snapshot,level.getGameTime());
    }

    public static void death(LivingEntity entity,RagBody body) {
        if (!(entity.level() instanceof ServerLevel level) || !body.dead()) return;
        Field f=field(level);
        Track t=f.alive.remove(entity.getId());
        if (t==null) {
            if (!"flesh".equals(Anatomy.material(entity))) return;
            t=new Track(++f.serial,entity);
        }
        t.dead=body;
        t.diedAt=level.getGameTime();
        t.pulse=0;
        t.dirty=true;
        t.living=null;
        f.dead.put(body.id(),t);
    }
    public static void remove(ServerLevel level,RagBody body) {
        Field f=LEVELS.get(level);
        if (f!=null && body.dead()) f.dead.remove(body.id());
    }

    static Segment find(List<Segment> pose,Wound w) {
        Segment part=null;
        for (var s:pose) {
            if (s.name().equals(w.bone())) return s;
            if (part==null && s.part()==w.part()) part=s;
        }
        return part;
    }

    private static final class Track {
        final int id,entityId;
        final UUID owner;
        final ArrayList<Wound> list=new ArrayList<>();
        LivingEntity living;
        RagBody dead;
        int pulse=80;
        long diedAt;
        boolean dirty=true, drained;
        Subject cached;
        Track(int id,LivingEntity entity) {
            this.id=id; owner=entity.getUUID(); entityId=entity.getId(); living=entity;
        }
        void add(Wound w) {
            if (list.size()>=MAX_WOUNDS) {
                int evict=0;
                for (int i=0;i<list.size();i++) if (list.get(i).pressure()==0) {evict=i;break;}
                list.remove(evict);
            }
            list.add(w); dirty=true;
        }
        void replace(int i,Wound next) { if (list.set(i,next)!=next) dirty=true; }
        void update(BodySnapshot snapshot,long now) {
            int rate=dead!=null || snapshot.cardiacArrest()?0:Math.clamp(Math.round(snapshot.bpm()/5)*5,0,250);
            if (rate!=pulse) {pulse=rate;dirty=true;}
            for (BodyPart part : PARTS) {
                var p=snapshot.part(part);
                var flow=p.externalBleeding();
                int stream=p.tourniquet() || p.bleeding()<.001f ? 0 :
                        flow.arterial()>0 ? ARTERY : flow.venous()>0 ? VEIN : CAPILLARY;
                int pressure=stream==0?0:Math.clamp(Math.round(flow.flow()*85),2,24);
                int wrap=p.bandaged()?1+(p.bandageSoak()>=.5f?2:p.bandageSoak()>=.12f||pressure>0?1:0):0;
                boolean closed=stream==0 && !p.openWound() && p.burn()<.05f;
                boolean active=false;
                for (int i=list.size()-1;i>=0;i--) {
                    var w=list.get(i);
                    if (w.part()!=part) continue;
                    if (closed && (p.integrity()>=.999f || now-w.born()>600)) {
                        list.remove(i); dirty=true; continue;
                    }
                    boolean flows=!active && w.kind()!=BURN && w.kind()!=BRUISE;
                    replace(i,w.flow(flows ? stream:0,flows ? pressure:0,wrap));
                    active|=flows;
                }
                // Legacy saves, non-combat amputation and environmental damage have no exact contact.
                if (!active && !closed && (stream>0 || list.stream().noneMatch(w->w.part()==part))) {
                    add(new Wound("",part,new Vec3(0,0,1),Direction.SOUTH,
                            p.burn()>.05f && stream==0?BURN:SCRAPE,10,stream,pressure,wrap,now));
                }
            }
        }
        float clot(long now) {
            float loss=0;
            for (int i=list.size()-1;i>=0;i--) {
                Wound w=list.get(i);
                long age=now-w.born();
                int duration=40+w.size()*12;
                if (age>duration+200) {list.remove(i);dirty=true;continue;}
                if (w.stream()==0) continue;
                int force=Math.round(w.size()*Math.max(0,1f-(float)age/duration));
                replace(i,w.flow(force==0 ? 0:w.stream(),force,0));
                loss+=force*(w.stream()==ARTERY?.082f:w.stream()==VEIN?.048f:.022f);
            }
            return Math.min(loss,4);
        }
        Subject view() {
            if (dirty) {
                cached=new Subject(id,owner,dead==null?entityId:dead.id(),dead!=null,pulse,List.copyOf(list));
                dirty=false;
            }
            return cached;
        }
        Vec3 location() { return dead!=null?dead.bounds().getCenter():living.position(); }
        void drip(Field f,long now) {
            Wound source=null;
            for (var w:list) if (w.pressure()>0 && (source==null || w.pressure()>source.pressure())) source=w;
            if (source==null || f.floor.full() || living!=null && (living.isInWater() || living.isInvisible())) return;
            if (source.stream()==CAPILLARY && (now+id)%30!=0) return;
            var s=find(dead!=null?dead.segments():Anatomy.pose(living),source);
            if (s!=null) f.floor.deposit(source.point(s),.003f+source.pressure()*.0019f,POOL,now);
        }
    }

    private static final class Field {
        final ServerLevel level;
        final BloodFloor floor;
        final Map<Integer,Track> alive=new HashMap<>(),dead=new HashMap<>();
        final Map<ServerPlayer,Map<Integer,Object>> viewers=new IdentityHashMap<>();
        final List<Burst> sprays=new ArrayList<>();
        int serial;
        LivingEntity lossTarget;
        DamageSource lossSource;
        Field(ServerLevel level) { this.level=level; floor=new BloodFloor(level,()->++serial); }
        Track track(LivingEntity entity) { return alive.computeIfAbsent(entity.getId(),id->new Track(++serial,entity)); }
        Track afterDeath(LivingEntity entity) {
            if (!entity.isAlive() || entity.isDeadOrDying()) for (Track t:dead.values())
                if (t.entityId==entity.getId() && t.owner.equals(entity.getUUID())) return t;
            return null;
        }
        void tick() {
            long now=level.getGameTime();
            if (idle() && viewers.isEmpty()) return;
            floor.tick(now);
            if (!alive.isEmpty()) {
                // A fatal bleed can synchronously move a track to the corpse map.
                for (var t:new ArrayList<>(alive.values())) {
                    var e=t.living;
                    if (e==null || e.isRemoved() || e.level()!=level || !e.isAlive() || t.list.isEmpty()) {
                        alive.remove(t.entityId);continue;
                    }
                    if (e instanceof Mob && (now+t.id)%20==0) {
                        float amount=t.clot(now);
                        if (amount>0) {
                            lossTarget=e; lossSource=e.damageSources().generic();
                            try { e.hurtServer(level,lossSource,amount); }
                            finally { lossTarget=null; lossSource=null; }
                        }
                    }
                    if (t.dead==null && (now+t.id)%10==0 && !level.players().isEmpty()) t.drip(this,now);
                }
            }
            for (Track t:dead.values()) {
                if (t.drained || t.list.isEmpty()) continue;
                if (now-t.diedAt>120) {
                    t.drained=true;
                    for (int i=0;i<t.list.size();i++) {
                        var w=t.list.get(i); if (w.stream()!=0) t.replace(i,w.flow(0,0,w.dressing()));
                    }
                } else if ((now+t.id)%10==0 && !level.players().isEmpty()) t.drip(this,now);
            }
            if (now%3!=0) return;
            viewers.keySet().removeIf(p->p.isRemoved() || p.level()!=level);
            if (idle()) {
                viewers.values().removeIf(Map::isEmpty);
                if (viewers.isEmpty()) return;
            }
            for (ServerPlayer p:level.players()) if (ServerPlayNetworking.canSend(p,TYPE)) sync(p);
            sprays.clear();
        }

        boolean idle() { return alive.isEmpty() && dead.isEmpty() && sprays.isEmpty() && floor.empty(); }
        void sync(ServerPlayer player) {
            Map<Integer,Object> known=viewers.computeIfAbsent(player,k->new HashMap<>());
            Set<Integer> left=new HashSet<>(known.keySet());
            List<Subject> changes=new ArrayList<>();
            List<Mark> stains=new ArrayList<>();
            List<Burst> hits=new ArrayList<>();
            Vec3 pos=player.position();
            for (var subjects:List.of(alive,dead)) for (Track t:subjects.values()) {
                if (t.list.isEmpty() || pos.distanceToSqr(t.location())>RANGE*RANGE ||
                        t.living!=null && t.living.isInvisibleTo(player) && t.living!=player) continue;
                left.remove(t.id);
                if (known.get(t.id)!=t.view() && changes.size()<64) { changes.add(t.view()); known.put(t.id,t.view()); }
            }
            for (Mark m:floor.marks.values()) {
                if (pos.distanceToSqr(m.point())>RANGE*RANGE) continue;
                left.remove(m.id());
                if (known.get(m.id())!=m && stains.size()<MAX_ROWS) {stains.add(m);known.put(m.id(),m);}
            }
            for (Burst b:sprays) if (pos.distanceToSqr(b.point())<RANGE*RANGE) hits.add(b);
            List<Integer> gone=new ArrayList<>();
            for (int id:left) {
                if (gone.size()>=MAX_ROWS) break;
                known.remove(id);gone.add(id);
            }
            if (!changes.isEmpty() || !stains.isEmpty() || !hits.isEmpty() || !gone.isEmpty())
                ServerPlayNetworking.send(player,new BloodDelta(level.dimension().identifier(),BloodFloor.LIFETIME,changes,stains,hits,gone));
        }
    }
}
