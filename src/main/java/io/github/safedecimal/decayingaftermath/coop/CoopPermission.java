package io.github.safedecimal.decayingaftermath.coop;

import io.github.safedecimal.decayingaftermath.medical.TreatmentKind;
import java.util.Locale;

/** Stable, directional consent bits. Append new rights; never reorder saved bits. */
public enum CoopPermission {
    INVENTORY_VIEW, INVENTORY_TAKE, INVENTORY_PUT, EQUIPMENT,
    BANDAGE, PRESSURE_DRESSING, SPLINT, REMOVE_SPLINT, TOURNIQUET, REMOVE_TOURNIQUET,
    ANTISEPTIC, FENTANYL, ANESTHETIC, ANTIBIOTICS, PAINKILLERS, NALOXONE, COAGULANT,
    COMBAT_STIMULANT, BLOOD_BAG, SALINE, ICE_PACK, CHEST_DRAIN, REMOVE_FOREIGN_BODY,
    ANTIDEPRESSANT, ANXIOLYTIC, HERBAL_TEA, POTIONS, BOTCHED_INJECTION,
    AMPUTATION, LOBOTOMY, CPR, AED, MANUAL_DEFIB, REDUCE_DISLOCATION;

    public static final long ALL_MASK = (1L << values().length) - 1;
    public long bit() { return 1L << ordinal(); }
    public String key() { return "abjection.coop.permission." + name().toLowerCase(Locale.ROOT); }
    public static boolean validMask(long mask) { return (mask & ~ALL_MASK) == 0; }
    public static CoopPermission forTreatment(TreatmentKind kind) {
        return switch (kind) {
            case HEALING_POTION, REGENERATION_POTION, POTION -> POTIONS;
            case DISLOCATION_REDUCTION -> REDUCE_DISLOCATION;
            default -> valueOf(kind.name());
        };
    }
}
