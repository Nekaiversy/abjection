package io.github.safedecimal.decayingaftermath.medical;

/** Subregions of the existing torso slot. Coordinates use the same front-view convention as the body UI. */
public enum TorsoRegion {
    LEFT_CHEST, RIGHT_CHEST, LEFT_ABDOMEN, RIGHT_ABDOMEN, UNKNOWN;

    public static TorsoRegion fromHit(double height, double side) {
        if (!Double.isFinite(height) || !Double.isFinite(side)) return UNKNOWN;
        if (height < .60) return side >= 0 ? LEFT_ABDOMEN : RIGHT_ABDOMEN;
        if (Math.abs(side) < .01) return UNKNOWN;
        return side > 0 ? LEFT_CHEST : RIGHT_CHEST;
    }
}
