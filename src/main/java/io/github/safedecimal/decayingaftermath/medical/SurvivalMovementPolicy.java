package io.github.safedecimal.decayingaftermath.medical;

import io.github.safedecimal.decayingaftermath.compat.MedicalCollapsePolicy;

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
}
