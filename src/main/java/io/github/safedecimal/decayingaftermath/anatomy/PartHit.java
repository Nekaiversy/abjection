package io.github.safedecimal.decayingaftermath.anatomy;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;

/** Retains the precise contact until the vanilla attack or projectile actually delivers damage. */
public final class PartHit extends EntityHitResult {
    private final Impact impact;
    public PartHit(LivingEntity target, Vec3 location, Impact impact) {
        super(target, location);
        this.impact = impact;
    }
    public Impact impact() { return impact; }
}
