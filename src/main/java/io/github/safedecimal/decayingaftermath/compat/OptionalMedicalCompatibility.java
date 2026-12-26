package io.github.safedecimal.decayingaftermath.compat;

/** Intercept only the legacy Cruor effects that would duplicate BLooDA. No reflective emitters. */
public final class OptionalMedicalCompatibility {
    private OptionalMedicalCompatibility() {}
    public static boolean cruorSupported() {
        return net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded("cruor");
    }
}
