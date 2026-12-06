package io.github.safedecimal.decayingaftermath.client;

import net.minecraft.world.phys.Vec3;

/** Geometry shared by native ragdoll targeting and its range/occlusion checks. */
public final class CoopRagdollAim {
    private CoopRagdollAim() {}

    /** Returns the first ray/sphere contact, or NaN when the native part proxy is not hit. */
    public static double hitDistance(Vec3 start, Vec3 end, Vec3 center, double radius, double maxReach) {
        if (start == null || end == null || center == null || !Double.isFinite(radius) || radius <= 0
                || !Double.isFinite(maxReach) || maxReach < 0) return Double.NaN;
        Vec3 ray = end.subtract(start);
        double length = ray.length();
        if (!Double.isFinite(length) || length <= 1.0e-6) return Double.NaN;
        Vec3 direction = ray.scale(1.0 / length);
        Vec3 offset = center.subtract(start);
        double along = offset.dot(direction);
        if (along < 0 || along > length) return Double.NaN;
        double perpendicularSquared = offset.lengthSqr() - along * along;
        double radiusSquared = radius * radius;
        if (!Double.isFinite(perpendicularSquared) || perpendicularSquared >= radiusSquared) return Double.NaN;
        double distance = Math.max(0, along - Math.sqrt(radiusSquared - perpendicularSquared));
        return distance <= maxReach && distance <= length ? distance : Double.NaN;
    }

    public static boolean blockedBefore(double hitDistance, double obstructionDistance) {
        return Double.isFinite(hitDistance) && hitDistance >= 0 && Double.isFinite(obstructionDistance)
                && obstructionDistance + 1.0e-3 < hitDistance;
    }
}
