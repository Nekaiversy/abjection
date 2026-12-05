package io.github.safedecimal.decayingaftermath.medical;

import java.util.Locale;

/** Keeps the helper's observations separate from sensations experienced by the patient. */
public final class CareThoughts {
    private static final String PREFIX = "abjection.coop.thought.";
    public record Reactions(String actor, String patient) { }
    private static final Reactions NONE = new Reactions(null, null);
    private CareThoughts() { }

    public static Reactions treatment(TreatmentKind kind, boolean self) {
        String personal = switch (kind) {
            case AMPUTATION -> "abjection.thought.amputated";
            case LOBOTOMY -> "abjection.thought.lobotomy_done";
            default -> null;
        };
        return self ? new Reactions(personal, null)
                : new Reactions(PREFIX + kind.name().toLowerCase(Locale.ROOT), personal);
    }

    public static Reactions botched(String symptom, boolean self) {
        if (symptom == null || symptom.isBlank()) return NONE;
        return self ? new Reactions(symptom, null)
                : new Reactions(PREFIX + "botched_injection", symptom);
    }

    public static String removed(TreatmentKind device, boolean self) {
        if (self) return null;
        return switch (device) {
            case TOURNIQUET -> PREFIX + "removed_tourniquet";
            case SPLINT -> PREFIX + "removed_splint";
            default -> null;
        };
    }

    public static String defibrillation(DefibShockPolicy.Result result, boolean self) {
        if (self) return null;
        return switch (result) {
            case CONVERTED -> PREFIX + "defib_restored";
            case ARRHYTHMIA, ARREST -> PREFIX + "defib_harm";
            case BLOCKED, NO_CONVERSION -> PREFIX + "defib_no_effect";
            case REJECTED -> null;
        };
    }

    /** One accepted procedure emits once, rather than once per dose/progress packet. */
    public static final class Procedure {
        private boolean announced;

        public Reactions applied(TreatmentKind kind, boolean self, boolean tookEffect) {
            return once(tookEffect ? treatment(kind, self) : NONE);
        }

        public Reactions botched(String symptom, boolean self) {
            return once(CareThoughts.botched(symptom, self));
        }

        private Reactions once(Reactions reactions) {
            if (announced) return NONE;
            if (reactions.actor() != null || reactions.patient() != null) announced = true;
            return reactions;
        }
    }
}
