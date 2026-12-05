package io.github.safedecimal.decayingaftermath.client;

/** CU's momentum-based dislocation reduction, expressed in its 1048x1048 UI coordinate space. */
public final class DislocationMotion {
    public static final double FINISH_X = 375.0;
    public static final double FINISH_Y = 54.6;
    public static final double MAX_PAIN = 75.0;
    public static final double MAX_BONE_SPEED = 60.0;
    public static final double MIN_HAND_SPEED = 4.0;

    public record Point(double x, double y) {
        public double distance(Point other) { return Math.hypot(x - other.x, y - other.y); }
    }

    private double boneX, boneY, velocityX, velocityY, pain, handRecoilX, handRecoilY;
    private boolean complete;

    public DislocationMotion(double timer, double angleRadians, double initialPain) {
        double safeTimer = clamp(timer, 0, 100);
        double angle = clamp(angleRadians, -Math.PI / 3, Math.PI / 3);
        boneX = FINISH_X + Math.cos(angle) * safeTimer * 5;
        boneY = FINISH_Y + Math.sin(angle) * safeTimer * 5;
        pain = clamp(initialPain, 0, 100);
    }

    public Point bone() { return new Point(boneX, boneY); }
    public Point velocity() { return new Point(velocityX, velocityY); }
    public Point handRecoil() { return new Point(handRecoilX, handRecoilY); }
    public double pain() { return pain; }
    public double remainingPercent() { return clamp(bone().distance(finish()), 0, 500) * .2; }
    public boolean complete() { return complete; }

    /** Applies the untooled-hand strike used by CU's default DislocationMinigame constructor. */
    public boolean strike(boolean hitBone, boolean handClicking, double handVelocityX, double handVelocityY,
            double impulseFactor, double painIncrease) {
        double handSpeed = Math.hypot(handVelocityX, handVelocityY);
        if (complete || pain > MAX_PAIN || speed() > MAX_BONE_SPEED || !hitBone || !handClicking
                || handSpeed < MIN_HAND_SPEED || impulseFactor < .7 || impulseFactor > 1.3) return false;
        double multiplier = impulseFactor * 20.0;
        velocityX += handVelocityX * multiplier;
        velocityY += handVelocityY * multiplier;
        pain = clamp(pain + clamp(painIncrease, 15, 24), 0, 100);
        handRecoilX = -handVelocityX * .2;
        handRecoilY = -handVelocityY * .2;
        return true;
    }

    /** One rendered-frame update; CU uses position += velocity*dt*3.5 and linear damping at 3.5/s. */
    public void tick(double deltaSeconds) {
        if (complete || !Double.isFinite(deltaSeconds) || deltaSeconds <= 0) return;
        double dt = Math.min(deltaSeconds, 1.0);
        boneX = clamp(boneX + velocityX * dt * 3.5, -500, 900);
        boneY = clamp(boneY + velocityY * dt * 3.5, -500, 500);
        double damping = Math.min(1.0, dt * 3.5);
        velocityX *= 1.0 - damping;
        velocityY *= 1.0 - damping;
        if (bone().distance(finish()) * .2 < 3.0) complete = true;
    }

    public static Point finish() { return new Point(FINISH_X, FINISH_Y); }
    private double speed() { return Math.hypot(velocityX, velocityY); }
    private static double clamp(double value, double min, double max) {
        return Double.isFinite(value) ? Math.max(min, Math.min(max, value)) : min;
    }
}
