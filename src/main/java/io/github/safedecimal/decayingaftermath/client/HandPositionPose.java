package io.github.safedecimal.decayingaftermath.client;

/** The visible palm reaches from the same off-screen arm origin at every tool and grip state. */
public record HandPositionPose(double x, double y, float roll, float pitch, float yaw) {
    public static HandPositionPose at(double x, double y, double width, double height, boolean leftHand) {
        double w = Double.isFinite(width) && width > 0 ? width : 256;
        double h = Double.isFinite(height) && height > 0 ? height : 256;
        x = Double.isFinite(x) ? x : w * .5;
        y = Double.isFinite(y) ? y : h * .5;
        // A lower shoulder/forearm origin gives a continuous reach, including the bottom edge.
        double dx = w * (leftHand ? .15 : .85) - x;
        double dy = h * 1.35 - y;
        double depth = h * 2;
        return new HandPositionPose(x, y,
                (float) Math.atan2(-dx, Math.max(h * .1, dy)),
                (float) Math.toDegrees(Math.atan2(dy, depth)),
                (float) Math.toDegrees(Math.atan2(dx, depth)));
    }
}
