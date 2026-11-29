package io.github.safedecimal.decayingaftermath.medical;

/**
 * Hydrodynamic water-entry slamming trauma and molten lava impact physics.
 * Models real water incompressibility (slamming force proportional to rho * A * v^2):
 * shallow puddles do not save from high falls, and deep water becomes injurious >8m and critical/fatal >35-70m.
 */
public final class FluidImpactTrauma {
    private FluidImpactTrauma() { }

    public record WaterImpact(
            float fallDamageEquivalent,
            float torsoInternalBleed,
            float lungCollapse,
            float oxygenDrop
    ) {
        public static final WaterImpact NONE = new WaterImpact(0f, 0f, 0f, 0f);
        public boolean hasTrauma() {
            return fallDamageEquivalent > 0f || torsoInternalBleed > 0f || lungCollapse > 0f || oxygenDrop > 0f;
        }
    }

    public static WaterImpact assessWaterImpact(double fallBlocks, double verticalSpeedBlocksPerTick, int waterDepthBlocks) {
        if (!Double.isFinite(fallBlocks) || !Double.isFinite(verticalSpeedBlocksPerTick)
                || fallBlocks <= 0.0 || verticalSpeedBlocksPerTick <= 0.30) {
            return WaterImpact.NONE;
        }
        int depth = Math.max(0, waterDepthBlocks);
        if (depth == 0) {
            return new WaterImpact((float) fallBlocks, 0f, 0f, 0f);
        }
        if (depth == 1) {
            // 1m shallow water (e.g. MLG bucket on solid stone) only slightly cushions the bottom impact.
            if (fallBlocks <= 4.5) return WaterImpact.NONE;
            float eq = (float) ((fallBlocks - 3.5) * 0.85);
            float bleed = fallBlocks > 14 ? (float) Math.min(0.45, (fallBlocks - 14) * 0.012) : 0f;
            float collapse = fallBlocks > 16 ? (float) Math.min(0.40, (fallBlocks - 16) * 0.010) : 0f;
            float oxy = fallBlocks > 12 ? (float) Math.min(0.40, (fallBlocks - 12) * 0.012) : 0f;
            return new WaterImpact(eq, bleed, collapse, oxy);
        }
        if (depth == 2) {
            if (fallBlocks <= 6.0) return WaterImpact.NONE;
            float eq = (float) ((fallBlocks - 5.5) * 0.65);
            float bleed = fallBlocks > 16 ? (float) Math.min(0.45, (fallBlocks - 16) * 0.010) : 0f;
            float collapse = fallBlocks > 18 ? (float) Math.min(0.40, (fallBlocks - 18) * 0.010) : 0f;
            float oxy = fallBlocks > 14 ? (float) Math.min(0.45, (fallBlocks - 14) * 0.011) : 0f;
            return new WaterImpact(eq, bleed, collapse, oxy);
        }
        // Deep water (>= 3m): safe diving up to ~8m; slamming trauma rises rapidly above 12-15m.
        if (fallBlocks <= 8.0) return WaterImpact.NONE;
        double eq;
        if (fallBlocks <= 15.0) {
            eq = (fallBlocks - 8.0) * 0.40;
        } else if (fallBlocks <= 35.0) {
            eq = 2.8 + (fallBlocks - 15.0) * 0.72;
        } else {
            eq = 17.2 + (fallBlocks - 35.0) * 1.25;
        }
        float internalBleed = fallBlocks > 14.0 ? (float) Math.min(0.60, (fallBlocks - 14.0) * 0.011) : 0f;
        float lungCollapse = fallBlocks > 15.0 ? (float) Math.min(0.65, (fallBlocks - 15.0) * 0.012) : 0f;
        float oxygenDrop = fallBlocks > 12.0 ? (float) Math.min(0.65, (fallBlocks - 12.0) * 0.011) : 0f;
        return new WaterImpact((float) eq, internalBleed, lungCollapse, oxygenDrop);
    }

    /** Molten silicate lava (~2.8x water density, high viscosity): behaves like hitting a dense crust. */
    public static float lavaFallEquivalent(double fallBlocks) {
        if (!Double.isFinite(fallBlocks) || fallBlocks <= 4.0) return 0f;
        return (float) ((fallBlocks - 3.5) * 0.90);
    }
}
