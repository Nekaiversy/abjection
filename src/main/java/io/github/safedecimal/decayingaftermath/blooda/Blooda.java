package io.github.safedecimal.decayingaftermath.blooda;

import io.github.safedecimal.decayingaftermath.anatomy.Anatomy;
import io.github.safedecimal.decayingaftermath.anatomy.Impact;
import io.github.safedecimal.decayingaftermath.anatomy.Severance;
import io.github.safedecimal.decayingaftermath.anatomy.Segment;
import io.github.safedecimal.decayingaftermath.medical.BleedProfile;
import io.github.safedecimal.decayingaftermath.medical.BodyPart;
import io.github.safedecimal.decayingaftermath.medical.BodySnapshot;
import io.github.safedecimal.decayingaftermath.ragdola.RagBody;
import io.github.safedecimal.decayingaftermath.server.ServerMedicalSystem;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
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
    private static AttachmentType<MobBlood> mobBlood;
    static final int MAX_WOUNDS=limit("maxWounds",12,6,24);
    private static final BodyPart[] PARTS=BodyPart.values();
    private static final int RANGE=limit("range",48,16,96);
    static int limit(String key,int fallback,int min,int max) {
        return Math.clamp(Integer.getInteger("abjection.blooda."+key,fallback),min,max);
    }
    static BloodFloor floor(ServerLevel level){return field(level).floor;}
    private static Field field(ServerLevel level) { return LEVELS.computeIfAbsent(level,Field::new); }

    public static void register() {
        mobBlood=MobBlood.register();
        PayloadTypeRegistry.clientboundPlay().register(TYPE,CODEC);
        ServerEntityEvents.ENTITY_LOAD.register((entity,level)->{
            if (entity instanceof Mob mob) {
                var saved=mob.getAttached(mobBlood);
                if (saved!=null && !saved.wounds().isEmpty()) field(level).track(mob);
            }
        });
        ServerLevelEvents.LOAD.register((server,level)->field(level));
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
        int kind=io.github.safedecimal.decayingaftermath.compat.TaczImpact.current(entity,source)!=null
                ? PUNCTURE : injury(source,damage);
        int intensity=size;
        long now=level.getGameTime();
        int rgb=BloodColor.DEFAULT;
        if ((flesh || "bone".equals(material)) && f.afterDeath(entity)==null
                && Severance.hit(entity,source,hit,damage)) return;
        if (flesh) {
            Vec3 local=s.toLocal(hit.point()), h=s.half();
            Vec3 pos=new Vec3(ratio(local.x,h.x),ratio(local.y,h.y),ratio(local.z,h.z));
            Direction face=Direction.getApproximateNearest(s.unrotate(hit.normal()));
            // Death hooks may run inside the original damage call, before its post-mitigation callback.
            Track track=f.afterDeath(entity);
            if (track==null) track=f.track(entity);
            if (kind==BURN) track.list.removeIf(w->w.part()==s.part() && w.kind()==BURN);
            BodySnapshot body=entity instanceof ServerPlayer p ? track.snapshot(p,now) : null;
            int stream=kind==BURN || kind==BRUISE ? 0 : body!=null ? track.hitStream(s.part(),body,now)
                    : size>=16 && kind!=SCRAPE ? ARTERY : size>=9 ? VEIN : CAPILLARY;
            if (body!=null && stream==0 && kind==SCRAPE) kind=BRUISE;
            if (stream!=0) track.list.removeIf(w->w.part()==s.part() && w.bone().isEmpty() && w.stream()==stream);
            rgb=body==null ? BloodColor.mob(entity,stream) : BloodColor.player(body,body.part(s.part()).externalBleeding());
            track.add(new Wound(s.name(),s.part(),pos,face,kind,size,stream,BloodFlow.initial(stream,size),0,now,rgb));
            if (body!=null && track.dead==null) track.update(body,now);
            else if (track.dead!=null) track.passive(now,0);
            else track.saveMob();
            // A burst must use this exact contact, even if another wound opened on the same tick.
            if (stream==0 || track.remaining<=0) return;
            intensity=BloodFlow.burst(stream,size);
            rgb=track.contactTint(pos);
            if (rgb<0) return;
            BloodGear.onHit(entity,source,s.part(),rgb);
            if(!entity.isInvisible()) f.floor.impact(hit.point(),hit.normal(),intensity,now,rgb);
        } else if ("slime".equals(material)) {
            rgb=BloodColor.SLIME;
            f.floor.deposit(hit.point(),size*.003f,SLIME,now,rgb);
        }
        if (f.sprays.size()<96 && !entity.isInvisible())
            f.sprays.add(new Burst(hit.point(),hit.normal(),material,intensity,rgb));
    }

    /** The fragment has its own small finite reserve. Its owner keeps only the remainder. */
    public static void severed(LivingEntity entity,BodyPart part,Impact stump,RagBody fragment,float share) {
        if (!(entity.level() instanceof ServerLevel level)) return;
        long now=level.getGameTime();
        Field f=field(level);
        if (!"flesh".equals(Anatomy.material(entity))) {
            if (f.sprays.size()<96 && !entity.isInvisible())
                f.sprays.add(new Burst(stump.point(),stump.normal(),"bone",14,BloodColor.DEFAULT));
            return;
        }
        Track parent=f.track(entity);
        var first=fragment.segments().getFirst();
        var body=entity instanceof ServerPlayer player ? ServerMedicalSystem.get(player).snapshot() : null;
        int rgb=body==null?BloodColor.mob(entity,ARTERY):BloodColor.player(body,new BleedProfile(0,0,1));
        if (body==null) {
            share=parent.remaining*(part.isLeg()?.065f:.035f)*(first.slice().end()-first.slice().start())/16f;
            parent.remaining=Math.max(0,parent.remaining-share);
        } else parent.remaining=body.blood();
        var piece=new Track(++f.serial,parent,fragment,share,now);
        // Move old wounds with their actual piece of skin. Do not copy the whole limb's
        // history to both sides or rescale the entire history onto the shortened stump.
        var removed=new HashMap<String,Segment.Slice>();
        for (var s:fragment.segments()) removed.put(s.name(),s.slice());
        for (var wounds=parent.list.listIterator();wounds.hasNext();) {
            var wound=wounds.next();
            var interval=removed.get(wound.bone());
            if (interval!=null) {
                var contact=BloodFlow.partition(wound,interval);
                if (contact.detached()) {
                    piece.add(contact.wound());
                    wounds.remove();
                } else wounds.set(contact.wound());
            } else if (wound.part()==part && wound.bone().isEmpty()) wounds.remove();
        }
        var anchor=stump.segment();
        var local=anchor.toLocal(stump.point());
        Vec3 h=anchor.half();
        Vec3 pos=new Vec3(ratio(local.x,h.x),ratio(local.y,h.y),ratio(local.z,h.z));
        Direction face=Direction.getApproximateNearest(anchor.unrotate(stump.normal()));
        parent.add(new Wound(anchor.name(),part,pos,face,STUMP,24,ARTERY,parent.remaining>0?30:0,0,now,rgb));
        if (body!=null) parent.update(body,now);
        else parent.saveMob();
        piece.add(new Wound(first.name(),part,Vec3.Y_AXIS,Direction.UP,STUMP,18,ARTERY,
                share>0?14:0,0,now,rgb));
        piece.passive(now,0);
        f.dead.put(fragment.id(),piece);
        if (parent.remaining>0 && f.sprays.size()<96 && !entity.isInvisible())
            f.sprays.add(new Burst(stump.point(),stump.normal(),"flesh",56,rgb));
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
                case "zombie","husk","drowned","zombie_villager","zombified_piglin","wolf","spider","vindicator","piglin_brute",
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
                if (p.bleeding()>0 || p.openWound() || p.burn()>.05f || part.isLimb() && p.limb().retained()<3) {
                    t=field(level).track(player);break;
                }
            }
        }
        if (t!=null) t.medical(snapshot,level.getGameTime());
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
        if (entity instanceof ServerPlayer player) t.update(ServerMedicalSystem.get(player).snapshot(),t.diedAt);
        t.pulse=0;
        t.dirty=true;
        t.living=null;
        t.passive(t.diedAt,0);
        f.dead.put(body.id(),t);
    }
    public static void cutCorpse(ServerPlayer player,RagBody body,Impact hit) {
        var weapon=player.getMainHandItem();
        if (!weapon.is(ItemTags.SWORDS) && !weapon.is(ItemTags.AXES)) return;
        var f=LEVELS.get(player.level());
        if (f==null) return;
        var track=f.dead.get(body.id());
        if (track==null || track.remaining<=0) return;
        Segment segment=hit.segment();
        Vec3 local=segment.toLocal(hit.point()), h=segment.half();
        Vec3 pos=new Vec3(ratio(local.x,h.x),ratio(local.y,h.y),ratio(local.z,h.z));
        int rgb=body.appearance().player()?BloodColor.DEFAULT:BloodColor.mob(body.appearance().type(),VEIN,.45,1);
        long now=player.level().getGameTime();
        track.add(new Wound(segment.name(),segment.part(),pos,Direction.getApproximateNearest(segment.unrotate(hit.normal())),
                CUT,13,VEIN,8,0,now,rgb));
        track.passive(now,0);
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
        int pulse=80, nextDrip;
        float remaining=1, initialReserve=1, capacity=1, pendingLoss;
        BodySnapshot lastMedical;
        int[] increased;
        long syncedAt,nextCapillary,nextVein;
        long diedAt,lastDrain;
        boolean dirty=true;
        Subject cached;
        Track(int id,Track parent,RagBody fragment,float share,long now) {
            this.id=id; owner=parent.owner; entityId=parent.entityId;
            dead=fragment; pulse=0; diedAt=now; capacity=parent.capacity;
            remaining=share; initialReserve=Math.max(.00001f,share);
        }
        Track(int id,LivingEntity entity) {
            this.id=id; owner=entity.getUUID(); entityId=entity.getId(); living=entity;
            lastDrain=entity.level().getGameTime();
            if (entity instanceof Mob) {
                capacity=Math.clamp(entity.getBbHeight()*entity.getBbWidth()*entity.getBbWidth()/.72f,.3f,3);
                var saved=entity.getAttached(mobBlood);
                if (saved!=null) {
                    remaining=saved.remaining();
                    for (var w:saved.wounds()) add(w);
                }
            }
        }
        void saveMob() {
            if (living instanceof Mob mob && mob.isAlive())
                mob.setAttached(mobBlood,new MobBlood(remaining,List.copyOf(list)));
        }
        void add(Wound w) {
            if (list.size()>=MAX_WOUNDS) {
                int evict=0;
                for (int i=0;i<list.size();i++) {
                    var existing=list.get(i);
                    if (existing.kind()==STUMP) continue;
                    evict=i;
                    if (existing.pressure()==0) break;
                }
                list.remove(evict);
            }
            list.add(w); dirty=true;
        }
        void replace(int i,Wound next) { if (list.set(i,next)!=next) dirty=true; }
        int contactTint(Vec3 position) {
            // Wound.flow keeps the contact vector through all replacements.
            for (int i=list.size()-1;i>=0;i--) {
                Wound w=list.get(i);
                if (w.position()==position && w.pressure()>0) return w.rgb();
            }
            return -1;
        }
        BodySnapshot snapshot(ServerPlayer player,long now) {
            return lastMedical!=null && syncedAt==now ? lastMedical : ServerMedicalSystem.get(player).snapshot();
        }
        // syncBody runs just before hurt. Use the channel that actually increased, including
        // armour mitigation and medical modifiers, instead of inferring it from wound size.
        void medical(BodySnapshot snapshot,long now) {
            if (increased==null) increased=new int[PARTS.length];
            for (BodyPart part:PARTS) {
                var p=snapshot.part(part);
                var prior=lastMedical==null ? BleedProfile.NONE : lastMedical.part(part).externalBleeding();
                float scale=p.bandaged() && !p.amputated() ? .7f : 1f;
                var flow=p.externalBleeding();
                increased[part.ordinal()]=flow.arterial()>scale*prior.arterial() ? ARTERY :
                        flow.venous()>scale*prior.venous() ? VEIN : flow.capillary()>scale*prior.capillary() ? CAPILLARY : 0;
            }
            lastMedical=snapshot;
            syncedAt=now;
            update(snapshot,now);
        }
        int hitStream(BodyPart part,BodySnapshot body,long now) {
            if (lastMedical!=null && syncedAt==now) return increased[part.ordinal()];
            return stream(body.part(part).externalBleeding());
        }
        static int stream(BleedProfile flow) {
            return flow.arterial()>0 ? ARTERY : flow.venous()>0 ? VEIN : flow.capillary()>0 ? CAPILLARY : 0;
        }
        // Player medical saves contain the retained chain, even after the original hit expired.
        void restoreStump(BodyPart part,int retained,int color,long now) {
            boolean left=part==BodyPart.LEFT_ARM || part==BodyPart.LEFT_LEG;
            String side=left?"left_":"right_";
            String bone=switch (retained) {
                case 0 -> part.isArm()?"upper_torso":"lower_torso";
                case 1 -> side+(part.isArm()?"upper_arm":"thigh");
                default -> side+(part.isArm()?"lower_arm":"shin");
            };
            for (var wound:list) if (wound.part()==part && wound.kind()==STUMP && wound.bone().equals(bone)) return;
            list.removeIf(w->w.part()==part && (w.kind()==STUMP || w.bone().isEmpty()));
            Vec3 pos=retained>0 ? new Vec3(0,-1,0) : part.isArm()
                    ? new Vec3(left?1:-1,.48,0) : new Vec3(left?.475:-.475,-1,0);
            Direction normal=retained==0 && part.isArm() ? (left?Direction.EAST:Direction.WEST) : Direction.DOWN;
            add(new Wound(bone,part,pos,normal,STUMP,24,ARTERY,0,0,now,color));
        }
        void update(BodySnapshot snapshot,long now) {
            remaining=snapshot.blood();
            int rate=dead!=null || snapshot.cardiacArrest()?0:Math.clamp(Math.round(snapshot.bpm()/5)*5,0,250);
            if (rate!=pulse) {pulse=rate;dirty=true;}
            for (BodyPart part : PARTS) {
                var p=snapshot.part(part);
                var flow=remaining<=0 || p.tourniquet() || p.bleeding()<.001f ? BleedProfile.NONE : p.externalBleeding();
                boolean shortened=part.isLimb() && p.limb().retained()<3;
                if (shortened) restoreStump(part,p.limb().retained(),BloodColor.player(snapshot,flow),now);
                int wrap=p.bandaged()?1+(p.bandageSoak()>=.5f?2:p.bandageSoak()>=.12f||flow.total()>0?1:0):0;
                boolean closed=flow.total()==0 && !p.openWound() && p.burn()<.05f;
                int fallback=-1;
                boolean located=false;
                // Each medical channel belongs to its newest matching contact on this part.
                // A new scratch must not turn into an older arterial wound on the same arm.
                float cap=flow.capillary(),vein=flow.venous(),artery=flow.arterial();
                for (int i=list.size()-1;i>=0;i--) {
                    var w=list.get(i);
                    if (w.part()!=part) continue;
                    if (w.kind()==STUMP ? !shortened : closed && (p.integrity()>=.999f || now-w.born()>600)) {
                        list.remove(i); dirty=true;
                        if (fallback>i) fallback--;
                        continue;
                    }
                    if (w.bone().isEmpty()) { fallback=i; continue; }
                    located=true;
                    if (w.kind()==STUMP) {
                        var open=new BleedProfile(cap,vein,artery);
                        replace(i,w.flow(stream(open),BloodFlow.pressure(open),wrap,BloodColor.player(snapshot,open)));
                        cap=vein=artery=0;
                        continue;
                    }
                    BleedProfile channel=BleedProfile.NONE;
                    if (w.stream()==ARTERY && artery>0) { channel=new BleedProfile(0,0,artery); artery=0; }
                    if (w.stream()==VEIN && vein>0) { channel=new BleedProfile(0,vein,0); vein=0; }
                    if (w.stream()==CAPILLARY && cap>0) { channel=new BleedProfile(cap,0,0); cap=0; }
                    int rgb=channel==BleedProfile.NONE ? w.rgb() : BloodColor.player(snapshot,channel);
                    replace(i,w.flow(w.stream(),BloodFlow.pressure(channel),wrap,rgb));
                }
                // Legacy saves, non-combat amputation and environmental damage have no exact contact.
                BleedProfile rest=cap+vein+artery==0 ? BleedProfile.NONE : new BleedProfile(cap,vein,artery);
                int stream=stream(rest), pressure=BloodFlow.pressure(rest);
                if (fallback>=0 && stream==0 && located) {
                    list.remove(fallback); dirty=true;
                } else if (fallback>=0 || !closed && (stream>0 || !located)) {
                    int rgb=BloodColor.player(snapshot,rest);
                    if (fallback>=0) {
                        replace(fallback,list.get(fallback).flow(stream,pressure,wrap,rgb));
                        continue;
                    }
                    add(new Wound("",part,new Vec3(0,0,1),Direction.SOUTH,
                            p.burn()>.05f && stream==0?BURN:SCRAPE,10,stream,pressure,wrap,now,rgb));
                }
            }
        }
        void clot(long now) {
            float loss=0;
            boolean changed=false;
            int elapsed=(int)Math.clamp(now-lastDrain,0,5);
            lastDrain=now;
            for (int i=list.size()-1;i>=0;i--) {
                Wound w=list.get(i);
                long age=now-w.born();
                int duration=BloodFlow.clotTicks(w.stream(),w.size());
                if (age>duration+200 && w.kind()!=STUMP) {list.remove(i);changed=dirty=true;continue;}
                if (w.stream()==0 || w.pressure()==0 || remaining<=0) continue;
                int force=BloodFlow.clotted(w.stream(),w.size(),age);
                int rgb=BloodColor.mob(living,w.stream());
                var next=w.flow(w.stream(),force,0,rgb);
                changed|=next!=w;
                replace(i,next);
                loss+=BloodFlow.rate(w.stream(),force)*Math.clamp(age,0,elapsed);
            }
            float before=remaining;
            drain(loss);
            pendingLoss+=before-remaining;
            if (before!=remaining || changed) saveMob();
        }
        void drain(float loss) {
            remaining=BloodFlow.spend(remaining,loss,capacity);
            if (remaining>0) return;
            for (int i=0;i<list.size();i++) {
                var w=list.get(i);
                replace(i,w.flow(w.stream(),0,w.dressing(),w.rgb()));
            }
        }
        void passive(long now,int elapsed) {
            float loss=0;
            for (int i=0;i<list.size();i++) {
                var w=list.get(i);
                if (w.pressure()==0) continue;
                int force=BloodFlow.passive(w.stream(),w.size(),w.pressure(),
                        now-Math.max(w.born(),diedAt),remaining/initialReserve);
                replace(i,w.flow(w.stream(),force,w.dressing(),w.rgb()));
                loss+=BloodFlow.rate(w.stream(),force);
            }
            drain(loss*elapsed);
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
            if (remaining<=0 || f.floor.full() || living!=null && (living.isInWater() || living.isInvisible())) return;
            // Rotate sources within the existing one-deposit budget, keeping capillary drips slow.
            List<Segment> pose=null;
            for (int i=0;i<list.size();i++) {
                int index=(nextDrip+i)%list.size();
                Wound source=list.get(index);
                if (source.pressure()==0 || source.stream()==CAPILLARY && now<nextCapillary
                        || source.stream()==VEIN && now<nextVein) continue;
                if (pose==null) pose=dead!=null ? dead.segments() : Anatomy.pose(living);
                var s=find(pose,source);
                if (s==null) continue;
                f.floor.deposit(source.point(s),BloodFlow.poolArea(source.stream(),source.pressure()),POOL,now,source.rgb());
                if (source.stream()==CAPILLARY) nextCapillary=now+30;
                if (source.stream()==VEIN) nextVein=now+10;
                nextDrip=index+1;
                break;
            }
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
        Field(ServerLevel level) {
            this.level=level;
            floor=new BloodFloor(level,()->++serial);
            BloodMarkData.attach(level,floor);
        }
        Track track(LivingEntity entity) { return alive.computeIfAbsent(entity.getId(),id->new Track(++serial,entity)); }
        Track afterDeath(LivingEntity entity) {
            if (!entity.isAlive() || entity.isDeadOrDying()) for (Track t:dead.values())
                if (!t.dead.appearance().fragment() && t.entityId==entity.getId() && t.owner.equals(entity.getUUID())) return t;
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
                    if (e==null || e.isRemoved() || e.level()!=level || !e.isAlive()
                            || t.list.isEmpty() && t.remaining>.20f) {
                        alive.remove(t.entityId);continue;
                    }
                    if ((now+t.id)%5!=0) continue;
                    if (e instanceof Mob) {
                        t.clot(now);
                        // Use the normal damage/death path. The loss source cannot open another wound.
                        boolean shock=t.remaining<=.20f;
                        if ((now+t.id)%20==0 && (shock || t.pendingLoss>=.006f)) {
                            float amount=shock ? e.getHealth()+e.getAbsorptionAmount()+1 :
                                    Math.min(4,e.getMaxHealth()*t.pendingLoss*.52f);
                            lossTarget=e; lossSource=e.damageSources().generic();
                            try { if (e.hurtServer(level,lossSource,amount)) t.pendingLoss=0; }
                            finally { lossTarget=null; lossSource=null; }
                        }
                    }
                    if (t.dead==null && !level.players().isEmpty()) t.drip(this,now);
                }
            }
            for (Track t:dead.values()) {
                if (t.remaining<=0 || t.list.isEmpty() || (now+t.id)%5!=0) continue;
                t.passive(now,(int)Math.clamp(now-t.diedAt,0,5));
                if (!level.players().isEmpty()) t.drip(this,now);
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
