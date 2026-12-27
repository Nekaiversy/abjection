package io.github.safedecimal.decayingaftermath.anatomy;

import io.github.safedecimal.decayingaftermath.blooda.Blooda;
import io.github.safedecimal.decayingaftermath.medical.BodyPart;
import io.github.safedecimal.decayingaftermath.medical.LimbState;
import io.github.safedecimal.decayingaftermath.medical.MedicalInjurySounds;
import io.github.safedecimal.decayingaftermath.ragdola.RagWorld;
import io.github.safedecimal.decayingaftermath.server.ServerMedicalSystem;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.Vec3;

/** Evaluated once on a confirmed post-mitigation contact. The client never requests a sever. */
public final class Severance {
    private static final Map<LivingEntity,LocalTrauma> DAMAGE=new WeakHashMap<>();
    private Severance() {}

    private static LocalTrauma.Mechanism mechanism(DamageSource source) {
        if (source.is(DamageTypeTags.IS_EXPLOSION)) return LocalTrauma.Mechanism.BLAST;
        if (source.is(DamageTypeTags.IS_PROJECTILE)) return LocalTrauma.Mechanism.PROJECTILE;
        if (!(source.getDirectEntity() instanceof LivingEntity actor)) return null;
        var item=actor.getMainHandItem();
        if (item.is(ItemTags.AXES)) return LocalTrauma.Mechanism.AXE;
        if (item.is(ItemTags.SWORDS)) return LocalTrauma.Mechanism.EDGE;
        return LocalTrauma.Mechanism.CRUSH;
    }

    static int chainIndex(Segment s) {
        String name=s.name();
        if (name.endsWith("hand") || name.endsWith("foot")) return 2;
        if (name.endsWith("lower_arm") || name.endsWith("shin")) return 1;
        return 0;
    }

    static double site(Segment s, Vec3 point, boolean player) {
        double down=Math.clamp((1-s.toLocal(point).y/s.half().y)*.5,0,1);
        if (!player) return (s.slice().start()+down*(s.slice().end()-s.slice().start()))/16.;
        int index=chainIndex(s);
        int top=LimbState.length(index);
        return (top+(LimbState.length(index+1)-top)*down)/12.;
    }

    static int playerCut(double site,int retained) {
        return Math.min(retained-1,site>=9.25/12?2:site>=4.9/12?1:0);
    }

    static int mobCut(Segment root,double site) {
        int end=root.slice().end();
        if (end<4 || root.half().y<.5*Math.max(root.half().x,root.half().z)) return 0;
        return Math.clamp((int)Math.round(site*16),2,end-2);
    }

    private static Impact bottom(Segment s) {
        var down=s.rotate(new Vec3(0,-1,0));
        return new Impact(s,s.center().add(down.scale(s.half().y)),down);
    }

    public static boolean hit(LivingEntity victim,DamageSource source,Impact hit,float amount) {
        Segment struck=hit.segment();
        BodyPart part=struck.part();
        if (!part.isLimb() || !(victim.level() instanceof ServerLevel level) || victim.isRemoved()
                || source.is(DamageTypeTags.IS_FIRE) || source.is(DamageTypeTags.IS_FALL)) return false;
        boolean player=victim instanceof ServerPlayer;
        if (!player && (!(victim instanceof Mob) || !struck.name().startsWith("/"))) return false;
        var shot=io.github.safedecimal.decayingaftermath.compat.TaczImpact.current(victim,source);
        if (shot!=null && !shot.verified()) return false;
        var type=shot!=null?LocalTrauma.Mechanism.PROJECTILE:mechanism(source);
        if (type==null) return false;
        Vec3 origin=source.getSourcePosition();
        if (source.getDirectEntity() instanceof LivingEntity actor) origin=actor.getEyePosition();
        Vec3 direction=origin==null?hit.normal().scale(-1):hit.point().subtract(origin).normalize();
        if (type==LocalTrauma.Mechanism.PROJECTILE && source.getDirectEntity()!=null
                && source.getDirectEntity().getDeltaMovement().lengthSqr()>1e-6)
            direction=source.getDirectEntity().getDeltaMovement().normalize();
        double angle=Math.max(0,-direction.dot(hit.normal()));
        double where=site(struck,hit.point(),player);
        double width=Math.sqrt(struck.half().x*struck.half().z)/.125;
        boolean joint=Math.abs(where-.5)<.10 || Math.abs(where-10./12)<.065;
        double load=shot==null?LocalTrauma.load(type,amount,angle,width,joint)
                :LocalTrauma.gunLoad(shot.gun(),shot.ammo(),amount,angle,width,joint,where);
        if (load<=0) return false;
        String chain=player?part.name():struck.name();
        if (!DAMAGE.computeIfAbsent(victim,ignored->new LocalTrauma()).strike(chain,where,load,level.getGameTime()))
            return false;

        var pose=Anatomy.pose(victim);
        int root=-1,keep=0;
        float share=0;
        Impact stump;
        if (victim instanceof ServerPlayer p) {
            var model=ServerMedicalSystem.get(p);
            int retained=model.snapshot().part(part).limb().retained();
            int surviving=playerCut(where,retained);
            if (surviving<0) return false;
            for (int i=1;i<pose.size();i++) {
                var s=pose.get(i);
                if (s.part()==part && chainIndex(s)==surviving) {root=i;break;}
            }
            if (root<0 || !model.amputate(part,surviving)) return false;
            share=model.transferLimbBlood(part,retained,surviving);
            var first=pose.get(root);
            var parent=pose.get(first.parent());
            stump=surviving>0?bottom(parent):parent.surface(first.toWorld(new Vec3(0,first.half().y,0)));
        } else {
            Mob mob=(Mob)victim;
            for (int i=1;i<pose.size();i++) if (pose.get(i).name().equals(struck.name())) {root=i;break;}
            if (root<0) return false;
            Segment first=pose.get(root);
            // A small accessory on a shared pivot cannot cut off the whole parent branch.
            if (first.parent()<0 || first.name().contains("#")) return false;
            keep=mobCut(first,where);
            if (!MobInjuries.cut(mob,first,keep)) return false;
            stump=keep>0 ? bottom(first.crop(0,keep)) : pose.get(first.parent()).surface(first.center());
        }
        List<Segment> chainParts=MobPosture.detached(pose,root,keep);
        var piece=RagWorld.fragment(victim,chainParts,hit.point(),direction);
        Blooda.severed(victim,part,stump,piece,share);
        level.playSound(null,victim.blockPosition(),MedicalInjurySounds.AMPUTATION,
                player?SoundSource.PLAYERS:SoundSource.NEUTRAL,.85f,.92f+victim.getRandom().nextFloat()*.16f);
        if (victim instanceof ServerPlayer p) {
            ServerMedicalSystem.mirrorHealth(p);
            ServerMedicalSystem.syncNow(p);
        }
        return true;
    }
}
