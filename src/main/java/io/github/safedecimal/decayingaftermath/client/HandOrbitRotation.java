package io.github.safedecimal.decayingaftermath.client;

/** Converts a circular mouse path into wrist rotation while keeping the hand at the pointer. */
public final class HandOrbitRotation {
    private static final double FULL_TURN = Math.PI * 2;
    private float angle;
    private double previousDirection;
    private boolean tracking;

    public float advance(double dx, double dy, boolean enabled) {
        if (!enabled || !Double.isFinite(dx) || !Double.isFinite(dy) || Math.hypot(dx, dy) < 0.5) {
            tracking = false;
            return angle;
        }
        double direction = Math.atan2(dy, dx);
        if (tracking) {
            // Keep the previous direction unwrapped. Comparing every sample
            // with a wrapped angle would cancel the turn at the +/-pi seam,
            // making a complete mouse orbit rotate only by its endpoint error.
            double delta = Math.IEEEremainder(direction - previousDirection, FULL_TURN);
            previousDirection += delta;
            angle = (float) Math.IEEEremainder(angle + delta, FULL_TURN);
        } else {
            previousDirection = direction;
        }
        tracking = true;
        return angle;
    }

    public float angle() { return angle; }
}
