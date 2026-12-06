package io.github.safedecimal.decayingaftermath.client;

/** Shift + held SDL middle button twists the arm about its long axis at a fixed grip. */
public final class HandAxisRotation {
    private static final HandAxisRotation SHARED = new HandAxisRotation();
    public static final int MIDDLE_BUTTON = 2;
    private static final double RADIANS_PER_PIXEL = Math.PI / 180;
    public static final double DEGREES_PER_SCROLL = 5;
    private float angle;
    private double previousX, anchorX, anchorY;
    private boolean active;

    /** One session calibration, retained when inventory and procedure screens are recreated. */
    public static HandAxisRotation shared() { return SHARED; }

    public boolean scroll(double amount, boolean shift) {
        if (!shift || !Double.isFinite(amount) || amount == 0) return false;
        angle = (float) Math.IEEEremainder(angle + Math.toRadians(amount * DEGREES_PER_SCROLL), Math.PI * 2);
        return true;
    }

    public double degrees() { return Math.toDegrees(angle); }

    public boolean begin(int button, boolean shift, double mouseX, double mouseY, double handX, double handY) {
        if (button != MIDDLE_BUTTON || !shift || !finite(mouseX, mouseY) || !finite(handX, handY)) return false;
        previousX = mouseX;
        anchorX = handX;
        anchorY = handY;
        active = true;
        return true;
    }

    public boolean drag(double mouseX, double mouseY, boolean shift) {
        if (!active) return false;
        if (!finite(mouseX, mouseY)) return true;
        if (shift) angle = (float) Math.IEEEremainder(angle + (mouseX - previousX) * RADIANS_PER_PIXEL, Math.PI * 2);
        previousX = mouseX;
        return true;
    }

    public boolean release(int button) {
        if (button != MIDDLE_BUTTON || !active) return false;
        active = false;
        return true;
    }

    public void cancel() { active = false; }
    public boolean active() { return active; }
    public float angle() { return angle; }
    public double anchorX() { return anchorX; }
    public double anchorY() { return anchorY; }
    private static boolean finite(double x, double y) { return Double.isFinite(x) && Double.isFinite(y); }
}
