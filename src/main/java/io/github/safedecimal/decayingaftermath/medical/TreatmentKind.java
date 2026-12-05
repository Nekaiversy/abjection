package io.github.safedecimal.decayingaftermath.medical;

public enum TreatmentKind {
    BANDAGE, PRESSURE_DRESSING, SPLINT, TOURNIQUET, FENTANYL,
    HEALING_POTION, REGENERATION_POTION, POTION, ANESTHETIC, ANTISEPTIC,
    ANTIBIOTICS, PAINKILLERS, NALOXONE, COAGULANT, COMBAT_STIMULANT,
    BLOOD_BAG, SALINE, ICE_PACK, CHEST_DRAIN, REMOVE_FOREIGN_BODY,
    ANTIDEPRESSANT, ANXIOLYTIC, HERBAL_TEA, BOTCHED_INJECTION, AMPUTATION, LOBOTOMY,
    DISLOCATION_REDUCTION;

    public boolean requiresLimb() { return this == SPLINT || this == TOURNIQUET || this == AMPUTATION || this == DISLOCATION_REDUCTION; }
    public boolean injection() {
        return this == FENTANYL || this == ANESTHETIC || this == NALOXONE
                || this == COMBAT_STIMULANT || this == BLOOD_BAG || this == SALINE
                || this == BOTCHED_INJECTION;
    }
    public boolean oral() {
        return this == ANTIBIOTICS || this == PAINKILLERS || this == COAGULANT
                || this == ANTIDEPRESSANT || this == ANXIOLYTIC || this == HERBAL_TEA;
    }
    public boolean simpleTool() { return this == ICE_PACK || this == CHEST_DRAIN || this == REMOVE_FOREIGN_BODY || this == LOBOTOMY; }
    public boolean reusable() { return this == REMOVE_FOREIGN_BODY; }
    public boolean requiresTorso() { return this == CHEST_DRAIN; }
}
