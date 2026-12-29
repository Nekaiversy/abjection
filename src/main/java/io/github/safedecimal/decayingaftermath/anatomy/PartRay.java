package io.github.safedecimal.decayingaftermath.anatomy;

import io.github.safedecimal.decayingaftermath.ragdola.RagWorld;
import io.github.safedecimal.decayingaftermath.ragdola.RagSpace;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import java.util.function.ToDoubleFunction;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;

/** Split the vanilla candidate query once. Non-living targets and dragon parts keep vanilla rules. */
public final class PartRay implements Predicate<Entity> {
    private static ToDoubleFunction<LivingEntity> clientFrame = entity -> 1;
    public static void setClientFrame(ToDoubleFunction<LivingEntity> frame) { clientFrame=frame; }
    private final Entity shooter;
    private final Vec3 from, to;
    private final AABB original;
    private final Predicate<Entity> filter;
    private final boolean pick, includeInside;
    private final float margin;
    private final ClipContext.Block block;
    private final List<EntityHitResult> hits = new ArrayList<>();

    public PartRay(Entity shooter, Vec3 from, Vec3 to, AABB original, Predicate<Entity> filter,
                   boolean pick, boolean includeInside, float margin, ClipContext.Block block) {
        this.margin=margin;
        this.block=block;
        this.shooter = shooter;
        this.from = from;
        this.to = to;
        this.original = original;
        this.filter = filter;
        this.pick = pick;
        this.includeInside = includeInside;
    }

    public AABB search() {
        // The vanilla search already includes a one-block margin. Account for outstretched arms/wings.
        return original.inflate(1);
    }

    @Override public boolean test(Entity entity) {
        if (!Anatomy.segmented(entity)) return original.intersects(entity.getBoundingBox()) && filter.test(entity);
        if (entity != shooter && filter.test(entity)) trace((LivingEntity)entity);
        return false;
    }

    private void trace(LivingEntity living) {
        if (pick && shooter.getRootVehicle()==living.getRootVehicle()) return;
        var body = RagWorld.live(living);
        boolean interpolated = (pick || shooter instanceof net.minecraft.world.entity.player.Player) && living.level().isClientSide();
        float partial = interpolated ? (float)clientFrame.applyAsDouble(living) : 1;
        if (body == null) {
            // Test the rendered position too. Even a pig's turning snout can reach past
            // the old margin, especially on a diagonal or with a scale attribute.
            double extent = Math.max(.55, Math.max(living.getBbWidth(),living.getBbHeight())*.75);
            if (living instanceof net.minecraft.world.entity.Mob mob && MobInjuries.prone(mob))
                extent=Math.max(extent,living.getType().getDimensions().height()*living.getScale());
            if (living instanceof net.minecraft.world.entity.animal.squid.Squid)
                extent=Math.max(extent,1.35*living.getScale());
            var broad = living.getBoundingBox().inflate(extent);
            if (partial != 1) broad = broad.move(Anatomy.origin(living,partial).subtract(living.position()));
            if (!broad.contains(from) && broad.clip(from,to).isEmpty()) return;
        }
        var parts = body == null ? Anatomy.rest(living,partial) :
                interpolated ? body.renderPose(living.level().getGameTime(),partial) : body.segments();
        Impact hit = Anatomy.clip(parts,from,to);
        if (hit==null && body==null && living instanceof Mob mob && !MobInjuries.injured(mob)
                && !Profiles.overridden(mob) && !parts.isEmpty()) {
            double pad=Math.clamp(Math.max(margin,.16*mob.getBbWidth()),.085,.25);
            hit=Anatomy.clip(parts,from,to,pad);
            // Holes between moving legs or shoulders still count for melee inside
            // the vanilla silhouette. Never extend the ray or reach through cover.
            if (hit==null && (pick || shooter instanceof net.minecraft.world.entity.player.Player)) {
                var box=mob.getBoundingBox().move(Anatomy.origin(mob,partial).subtract(mob.position()));
                var point=box.clip(from,to);
                if (point.isPresent()) hit=Anatomy.closest(parts,point.get());
            }
            if (hit!=null && (from.distanceToSqr(hit.point())>from.distanceToSqr(to)
                    || living.level().clipIncludingBorder(new ClipContext(from,hit.point(),block,
                    ClipContext.Fluid.NONE,shooter)).getType()!=HitResult.Type.MISS)) return;
        }
        if (hit == null) return;
        boolean inside = hit.segment().contains(from);
        if (inside && (!includeInside || pick && !living.canBePickedFromInside())) return;
        hits.add(new PartHit(living,inside ? from : hit.point(),hit));
    }

    public List<EntityHitResult> hits(Level level) {
        // A long ragdoll can be struck outside its owner's vanilla chunk-lookup bounds.
        var search = search();
        for (var body : RagSpace.near(level,search)) {
            if (body.dead() || !body.bounds().intersects(search)) continue;
            var entity = level.getEntity(body.appearance().entity());
            if (entity instanceof LivingEntity living && entity != shooter && body.owner().equals(entity.getUUID())
                    && !search.intersects(entity.getBoundingBox()) && filter.test(entity)) trace(living);
        }
        return hits;
    }

    public EntityHitResult nearest(Level level, EntityHitResult vanilla, double maxDistanceSqr) {
        EntityHitResult nearest = vanilla;
        double limit = vanilla == null ? maxDistanceSqr : from.distanceToSqr(vanilla.getLocation());
        for (var hit : hits(level)) {
            double d = from.distanceToSqr(hit.getLocation());
            if (d < limit || nearest == null && d == limit) {
                limit = d;
                nearest = hit;
            }
        }
        return nearest;
    }
}
