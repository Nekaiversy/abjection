package io.github.safedecimal.decayingaftermath.client;

import io.github.safedecimal.decayingaftermath.medical.BodySnapshot;

/** Small presentation rules kept separate so sleep suppression and entry animation stay testable. */
public final class CoopActivityHudPolicy {
    private static final double DROP_SECONDS=.42;
    private CoopActivityHudPolicy() {}

    public static boolean visible(int entryCount,BodySnapshot body,boolean aftermath,boolean hiddenHud) {
        return entryCount>0&&!aftermath&&!hiddenHud&&(body==null
                ||MedicalPresentationPolicy.sleepCircleAlpha(body,false)==0
                &&!UnconsciousPresentationPolicy.worldSoundsMuted(body));
    }

    /** Smooth slide progress from the top edge into its resting position. */
    public static double dropProgress(double elapsedSeconds) {
        double t=Double.isFinite(elapsedSeconds)?Math.clamp(elapsedSeconds/DROP_SECONDS,0,1):0;
        return t*t*(3-2*t);
    }
}
