package io.github.safedecimal.decayingaftermath.anatomy;

import io.github.safedecimal.decayingaftermath.ragdola.RagWorld;
import java.util.List;
import net.minecraft.util.Mth;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;

/** One set of world-space shapes for aim, damage, wounds, debug outlines and physics. */
public final class Anatomy {
    private Anatomy() {}

    public static List<Segment> rest(LivingEntity entity) {
        return rest(entity,1);
    }

    /** Use the same time for the origin, torso, gaze and gait, including during partial ticks. */
    public static List<Segment> rest(LivingEntity entity, float partial) {
        return entity instanceof Player player ? PlayerPose.build(player,partial) : MobPose.build(entity,partial);
    }

    static Vec3 origin(Entity e, float t) {
        return t==1 ? e.position() : new Vec3(Mth.lerp(t,e.xOld,e.getX()),
                Mth.lerp(t,e.yOld,e.getY()),Mth.lerp(t,e.zOld,e.getZ()));
    }

    static float bodyYaw(LivingEntity e, float headYaw, float t) {
        if (!(e.getVehicle() instanceof LivingEntity mount)) return Mth.rotLerp(t,e.yBodyRotO,e.yBodyRot);
        float yaw = Mth.rotLerp(t,mount.yBodyRotO,mount.yBodyRot);
        float offset = Math.clamp(Mth.wrapDegrees(headYaw-yaw),-85f,85f);
        return headYaw-offset+(Math.abs(offset)>50 ? .2f*offset : 0);
    }

    static float stride(LivingEntity e, float t) {
        if(e.isPassenger())return 0;
        return Mth.cos(e.walkAnimation.position(t)*.6662f)*e.walkAnimation.speed(t);
    }

    public static List<Segment> pose(LivingEntity entity) {
        var physical = RagWorld.pose(entity);
        return physical.isEmpty() ? rest(entity) : physical;
    }

    public static double mass(LivingEntity entity) { return Profiles.of(entity).mass(); }

    public static String material(LivingEntity entity) { return Profiles.of(entity).material(); }

    // Dragon parts already have separate vanilla IDs and damage routing, and must stay pickable as such.
    public static boolean segmented(Entity entity) {
        return entity instanceof LivingEntity && !(entity instanceof EnderDragon) && !(entity instanceof ArmorStand);
    }

    public static Impact clip(LivingEntity target, Vec3 from, Vec3 to) {
        return clip(pose(target),from,to);
    }

    public static Impact clip(List<Segment> segments, Vec3 from, Vec3 to) {
        Vec3 delta = to.subtract(from);
        double nearest = 1;
        Segment found = null;
        for (Segment s : segments) {
            double t = s.intersect(from,delta,nearest);
            if (t < nearest || t == nearest && found == null) {
                nearest = t;
                found = s;
            }
        }
        return found == null ? null : found.surface(from.add(delta.scale(nearest)));
    }

    public static Impact closest(LivingEntity entity, Vec3 point) {
        return closest(pose(entity), point);
    }

    private static Impact closest(List<Segment> segments, Vec3 point) {
        Impact best = null;
        double nearest = Double.POSITIVE_INFINITY;
        for (Segment segment : segments) {
            Impact candidate = segment.surface(point);
            double distance = point.distanceToSqr(candidate.point());
            if (distance < nearest) {
                nearest = distance;
                best = candidate;
            }
        }
        return best == null ? segments.getFirst().surface(segments.getFirst().center()) : best;
    }

    // Only the current damage call can consume a contact. Nested hits cannot inherit it by accident.
    private record Contact(Entity target, Entity direct, Impact hit) {}
    private static final ThreadLocal<Contact> ACTIVE = new ThreadLocal<>();

    public static final class ContactScope implements AutoCloseable {
        private final Contact previous;
        private ContactScope(Contact contact) {
            previous = ACTIVE.get();
            ACTIVE.set(contact);
        }
        @Override public void close() {
            if (previous == null) ACTIVE.remove();
            else ACTIVE.set(previous);
        }
    }

    public static ContactScope contact(Entity direct, EntityHitResult hit) {
        Entity target = hit.getEntity();
        Impact impact = hit instanceof PartHit part ? part.impact()
                : target instanceof LivingEntity living ? closest(living,hit.getLocation()) : null;
        return new ContactScope(new Contact(target,direct,impact));
    }

    /** Fallbacks are for indirect damage, vanilla AI contact attacks and other mods without a physical ray. */
    public static Impact impact(LivingEntity target, DamageSource source) {
        Contact active = ACTIVE.get();
        Entity direct = source.getDirectEntity();
        if (active != null && active.target == target && active.direct == direct && active.hit != null)
            return active.hit;
        var segments = pose(target);
        if (direct != null && source.is(DamageTypeTags.IS_PROJECTILE)) {
            Impact hit = clip(segments, direct.oldPosition(), direct.position().add(direct.getDeltaMovement()));
            return hit != null ? hit : closest(segments,direct.position());
        }
        Entity attacker = source.getEntity();
        if (attacker != null && !source.is(DamageTypeTags.IS_EXPLOSION)) {
            Vec3 start = attacker.getEyePosition();
            Impact hit = clip(segments,start,start.add(attacker.getHeadLookAngle().scale(1+start.distanceTo(target.position()))));
            return hit != null ? hit : closest(segments,start);
        }
        Vec3 position = source.getSourcePosition();
        if (position != null) return closest(segments,position);
        Segment root = segments.getFirst();
        return root.surface(root.toWorld(new Vec3(0,0,root.half().z)));
    }
}
