package io.github.safedecimal.decayingaftermath.medical;

import io.github.safedecimal.decayingaftermath.compat.MedicalCollapsePolicy;
import io.github.safedecimal.decayingaftermath.medical.BodySnapshot.PartSnapshot;

public final class SurvivalMovementPolicy {
    private SurvivalMovementPolicy() {}

    public static boolean canSprint(BodySnapshot body) {
        var survival = body.survival();
        return body.mode() != BodySnapshot.Mode.DEAD && !body.voluntarySleeping()
                && !MedicalCollapsePolicy.cannotWalk(body) && body.energy() >= .08f
                && survival.encumbrance() <= 1.8f && survival.nutrition() >= .08f && survival.hydration() >= .08f;
    }

    public static int vanillaFoodLevel(float nutrition) {
        return (int) (Math.clamp(nutrition, 0f, 1f) * 20);
    }

    public static double jumpPenalty(BodySnapshot body, boolean immobilized) {
        if (immobilized) return 1.0;
        PartSnapshot left = body.part(BodyPart.LEFT_LEG);
        PartSnapshot right = body.part(BodyPart.RIGHT_LEG);
        return Math.min(.95, (limbPenalty(left, left.fractured()) + limbPenalty(right, right.fractured())) * .6);
    }

    public static double limbPenalty(PartSnapshot limb) {
        return limbPenalty(limb, true);
    }

    private static double limbPenalty(PartSnapshot limb, boolean includeTissueDamage) {
        if (limb.amputated()) return .90;
        return (includeTissueDamage ? (1 - limb.integrity()) * .5 : 0)
                + (limb.fractured() ? limb.splinted() ? .12 : .45 : 0)
                + (limb.anesthetized() ? .8 : 0);
    }
}
