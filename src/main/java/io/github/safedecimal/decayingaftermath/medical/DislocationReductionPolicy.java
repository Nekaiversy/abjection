package io.github.safedecimal.decayingaftermath.medical;

/** Server-side timing bounds for a dislocation reduction procedure. */
public final class DislocationReductionPolicy {
    public static final long MINIMUM_TICKS = 40;
    public static final long MAXIMUM_TICKS = 2400;

    private DislocationReductionPolicy() {}

    public static boolean withinProcedureWindow(long startedAt,long now) {
        return now>=startedAt&&now-startedAt<=MAXIMUM_TICKS;
    }

    public static boolean canFinish(long startedAt,long now) {
        return withinProcedureWindow(startedAt,now)&&now-startedAt>=MINIMUM_TICKS;
    }
}
