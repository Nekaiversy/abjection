package io.github.safedecimal.decayingaftermath.medical;

import io.github.safedecimal.decayingaftermath.compat.MedicalCollapsePolicy;
import io.github.safedecimal.decayingaftermath.medical.BodySnapshot.PartSnapshot;

public final class SurvivalMovementPolicy {
    private SurvivalMovementPolicy() {}

    public static boolean canSprint(BodySnapshot body) {
        var survival = body.survival();
        return body.mode() != BodySnapshot.Mode.DEAD && !body.voluntarySleeping()
                && !MedicalCollapsePolicy.cannotWalk(body) && body.energy() >= .08f
                && survival.encumbrance() <= 1f && survival.nutrition() >= .08f && survival.hydration() >= .08f
                && survival.ventilation() >= .60f && body.oxygen() >= .55f && legMuscleFunction(body) >= .35f;
    }

    /** kg at which carrying becomes a heavy burden; maximum movable load is twice this value. */
    public static float carryingCapacityKg(BodySnapshot body,float baseCapacityKg,float backpackBonusKg) {
        float strength=body.survival().organs().strength();
        return Math.max(1,(baseCapacityKg+backpackBonusKg)*(.25f+.75f*strength));
    }

    public static float maximumLoadKg(float carryingCapacityKg) { return carryingCapacityKg*2; }

    public static boolean isOverloaded(BodySnapshot body) { return body.survival().encumbrance()>=2; }

    public static float legMuscleFunction(BodySnapshot body) {
        var organs=body.survival().organs();
        return (organs.muscleFunction(BodyPart.LEFT_LEG)+organs.muscleFunction(BodyPart.RIGHT_LEG))*.5f;
    }

    public static float muscleMovementPenalty(BodySnapshot body) { return (1-legMuscleFunction(body))*.3f; }

    public static float armMusclePenalty(BodySnapshot body) {
        var organs=body.survival().organs();
        return 1-(organs.muscleFunction(BodyPart.LEFT_ARM)+organs.muscleFunction(BodyPart.RIGHT_ARM))*.5f;
    }

    public static int vanillaFoodLevel(float nutrition) {
        return (int) (Math.clamp(nutrition, 0f, 1f) * 20);
    }

    public static double jumpPenalty(BodySnapshot body, boolean immobilized) {
        if (immobilized||isOverloaded(body)) return 1.0;
        PartSnapshot left = body.part(BodyPart.LEFT_LEG);
        PartSnapshot right = body.part(BodyPart.RIGHT_LEG);
        double injury=(limbPenalty(left,left.fractured()||left.dislocated())
                +limbPenalty(right,right.fractured()||right.dislocated()))*.6;
        double load=Math.clamp((body.survival().encumbrance()-.75f)*.7f,0,.9f);
        return Math.min(.95,injury+load+(1-legMuscleFunction(body))*.5f);
    }

    public static double limbPenalty(PartSnapshot limb) {
        return limbPenalty(limb, true);
    }

    private static double limbPenalty(PartSnapshot limb, boolean includeTissueDamage) {
        if (limb.amputated()) return .90;
        if (limb.limb().partial()) return limb.limb().retained()==1 ? .8 : .6;
        return (includeTissueDamage ? (1 - limb.integrity()) * .5 : 0)
                + ((limb.fractured()||limb.dislocated()) ? limb.splinted() ? .12 : .45 : 0)
                + (limb.anesthetized() ? .8 : 0);
    }
}
