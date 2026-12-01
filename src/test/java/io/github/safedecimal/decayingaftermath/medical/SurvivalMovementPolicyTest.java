package io.github.safedecimal.decayingaftermath.medical;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class SurvivalMovementPolicyTest {
    @Test void sprintUsesTheShownReservesAndRealMovementRestrictions() {
        assertTrue(SurvivalMovementPolicy.canSprint(body(1, 1, .8f, 0, BodySnapshot.Mode.CONSCIOUS)));
        assertTrue(SurvivalMovementPolicy.canSprint(body(.20f, .20f, .8f, 0, BodySnapshot.Mode.CONSCIOUS)));
        assertFalse(SurvivalMovementPolicy.canSprint(body(1, 1, .05f, 0, BodySnapshot.Mode.CONSCIOUS)));
        assertFalse(SurvivalMovementPolicy.canSprint(body(1, .05f, .8f, 0, BodySnapshot.Mode.CONSCIOUS)));
        assertFalse(SurvivalMovementPolicy.canSprint(body(.05f, 1, .8f, 0, BodySnapshot.Mode.CONSCIOUS)));
        assertFalse(SurvivalMovementPolicy.canSprint(body(1, 1, .8f, 2, BodySnapshot.Mode.CONSCIOUS)));
        assertFalse(SurvivalMovementPolicy.canSprint(body(1, 1, .8f, 0, BodySnapshot.Mode.UNCONSCIOUS)));
    }

    @Test void vanillaFoodIsAProjectionNotAnIndependentReserve() {
        assertEquals(20, SurvivalMovementPolicy.vanillaFoodLevel(1));
        assertEquals(19, SurvivalMovementPolicy.vanillaFoodLevel(.999f));
        assertEquals(8, SurvivalMovementPolicy.vanillaFoodLevel(.40f));
        assertEquals(0, SurvivalMovementPolicy.vanillaFoodLevel(0));
    }

    @Test void jumpStrengthReturnsWhenTheBoneHealsEvenWithTissueDamageAndASplint() {
        var model = new BodyModel();
        var leg = BodyPart.LEFT_LEG;
        model.damage(leg, 8, DamageKind.BLUNT);
        model.adminSetPart(leg, "integrity", .35f);
        assertTrue(model.treat(leg, TreatmentKind.SPLINT, 1));
        for (int tick = 0; tick < 20 * 60 * 2 - 1; tick++) model.tick(false, false);
        var fractured = model.snapshot();
        assertTrue(fractured.part(leg).fractured());
        assertTrue(SurvivalMovementPolicy.jumpPenalty(fractured, false) > 0);

        model.tick(false, false);
        var healed = model.snapshot();
        assertFalse(healed.part(leg).fractured());
        assertTrue(healed.part(leg).splinted());
        assertTrue(SurvivalMovementPolicy.limbPenalty(healed.part(leg)) > 0);
        assertEquals(0, SurvivalMovementPolicy.jumpPenalty(healed, false));
        assertEquals(1, SurvivalMovementPolicy.jumpPenalty(healed, true));
    }

    private static BodySnapshot body(float water, float food, float energy, float load, BodySnapshot.Mode mode) {
        var survival = new SurvivalSnapshot(water, food, 37, 0, 0, 1, 1, 0, 0, 0, 0, 0, 1, load, 0);
        return new BodySnapshot(1, 1, 1, 0, 0, 72, mode, 0, energy, 1,
                new BodyModel().snapshot().parts(), survival);
    }
}
