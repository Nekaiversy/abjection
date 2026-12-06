package io.github.safedecimal.decayingaftermath.medical;

/** Two seconds start when a collapsed player can actually walk again, never while still lying down. */
public final class MobRecoveryGrace {
    public static final int ESCAPE_TICKS = 40;
    private boolean observed;
    private boolean wasCollapsed;
    private long escapeUntil;

    public void observe(long tick, boolean collapsed, boolean alive, boolean exempt) {
        if (!alive || exempt) {
            observed = false; wasCollapsed = false; escapeUntil = 0;
            return;
        }
        if (observed && wasCollapsed && !collapsed) escapeUntil = tick + ESCAPE_TICKS;
        wasCollapsed = collapsed;
        observed = true;
    }

    public boolean ignoreTarget(long tick, boolean collapsed, boolean alive, boolean exempt) {
        return alive && !exempt && (collapsed || tick < escapeUntil);
    }

    public boolean blockMobHit(long tick, boolean lastStandIntro, boolean alive, boolean exempt) {
        return alive && !exempt && (lastStandIntro || tick < escapeUntil);
    }
}
