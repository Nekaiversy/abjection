package io.github.safedecimal.decayingaftermath.anatomy;

import io.github.safedecimal.decayingaftermath.ragdola.RagWorld;
import io.github.safedecimal.decayingaftermath.ragdola.RagSpace;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;

/** Split the vanilla candidate query once. Non-living targets and dragon parts keep vanilla rules. */
public final class PartRay implements Predicate<Entity> {
    private final Entity shooter;
    private final Vec3 from, to;
    private final AABB original;
    private final Predicate<Entity> filter;
    private final boolean pick, includeInside;
    private final List<EntityHitResult> hits = new ArrayList<>();

    public PartRay(Entity shooter, Vec3 from, Vec3 to, AABB original, Predicate<Entity> filter,
                   boolean pick, boolean includeInside) {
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
        var physical = RagWorld.pose(living);
        if (physical.isEmpty()) {
            double extent = Math.max(.55, Math.max(living.getBbWidth(),living.getBbHeight())*.6);
            var broad = living.getBoundingBox().inflate(extent);
            if (!broad.contains(from) && broad.clip(from,to).isEmpty()) return;
        }
        var parts = physical.isEmpty() ? Anatomy.rest(living) : physical;
        Impact hit = Anatomy.clip(parts,from,to);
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
