package io.github.safedecimal.decayingaftermath.medical;

/** Stable anatomical identifiers shared by saves, packets and the medical screen. */
public enum OrganType {
    HEART, LEFT_LUNG, RIGHT_LUNG, LIVER, STOMACH, PANCREAS, INTESTINES, LEFT_KIDNEY, RIGHT_KIDNEY;

    public String translationKey() { return "abjection.organ." + name().toLowerCase(java.util.Locale.ROOT); }
}
