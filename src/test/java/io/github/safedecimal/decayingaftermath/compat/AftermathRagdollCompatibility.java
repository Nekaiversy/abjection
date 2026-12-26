package io.github.safedecimal.decayingaftermath.compat;

/** Legacy duration conversion only. No external renderer or physics API is loaded. */
@Deprecated(forRemoval=true)
public final class AftermathRagdollCompatibility {
    private AftermathRagdollCompatibility() {}
    public static int lifetime(int ticks){return Math.clamp(ticks,0,72000)+1200;}
}
