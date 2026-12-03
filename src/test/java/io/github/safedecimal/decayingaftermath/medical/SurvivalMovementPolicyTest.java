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

    @Test void healingTheBoneRemovesItsJumpPenaltyWhileDamagedMuscleStillLimitsForce() {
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
        assertEquals((1-SurvivalMovementPolicy.legMuscleFunction(healed))*.5f,
                SurvivalMovementPolicy.jumpPenalty(healed, false),.00001);
        assertTrue(SurvivalMovementPolicy.jumpPenalty(healed,false)<SurvivalMovementPolicy.jumpPenalty(fractured,false));
        assertEquals(1, SurvivalMovementPolicy.jumpPenalty(healed, true));
    }

    @Test void strongPlayerCanMoveOneToTwoHundredKgButCannotSprintOrJumpWithATonne() {
        var healthy=body(1,1,1,0,BodySnapshot.Mode.CONSCIOUS);
        float capacity=SurvivalMovementPolicy.carryingCapacityKg(healthy,120,0);
        assertEquals(120,capacity);
        assertEquals(240,SurvivalMovementPolicy.maximumLoadKg(capacity));
        assertTrue(SurvivalMovementPolicy.canSprint(body(1,1,1,100/capacity,BodySnapshot.Mode.CONSCIOUS)));
        for(float kg:new float[]{150,200}) {
            var loaded=body(1,1,1,kg/capacity,BodySnapshot.Mode.CONSCIOUS);
            assertFalse(SurvivalMovementPolicy.isOverloaded(loaded));
            assertFalse(SurvivalMovementPolicy.canSprint(loaded));
            assertTrue(SurvivalMovementPolicy.jumpPenalty(loaded,false)>0);
            assertTrue(SurvivalMovementPolicy.jumpPenalty(loaded,false)<1);
        }
        var tonne=body(1,1,1,1000/capacity,BodySnapshot.Mode.CONSCIOUS);
        assertTrue(SurvivalMovementPolicy.isOverloaded(tonne));
        assertFalse(SurvivalMovementPolicy.canSprint(tonne));
        assertEquals(1,SurvivalMovementPolicy.jumpPenalty(tonne,false));
        assertEquals(144,SurvivalMovementPolicy.carryingCapacityKg(healthy,120,24));
    }

    @Test void injuredAndExhaustedMusclesReduceCapacityAndRecoverWithRest() {
        var healthy=body(1,1,1,0,BodySnapshot.Mode.CONSCIOUS);
        var muscles=OrganSnapshot.healthy();
        for(var part:BodyPart.values())muscles=muscles.withMuscle(part,.6f,.8f);
        var weak=withOrgans(healthy,muscles);
        assertTrue(SurvivalMovementPolicy.carryingCapacityKg(weak,120,0)<80);
        assertTrue(SurvivalMovementPolicy.jumpPenalty(weak,false)>0);
        assertEquals(120,SurvivalMovementPolicy.carryingCapacityKg(withOrgans(weak,OrganSnapshot.healthy()),120,0));
    }

    private static BodySnapshot withOrgans(BodySnapshot body,OrganSnapshot organs) {
        return new BodySnapshot(body.condition(),body.blood(),body.oxygen(),body.pain(),body.drug(),body.bpm(),
                body.mode(),body.consciousnessProgress(),body.energy(),body.consciousness(),body.parts(),body.survival().withOrgans(organs));
    }

    private static BodySnapshot body(float water, float food, float energy, float load, BodySnapshot.Mode mode) {
        var survival = new SurvivalSnapshot(water, food, 37, 0, 0, 1, 1, 0, 0, 0, 0, 0, 1, load, 0);
        return new BodySnapshot(1, 1, 1, 0, 0, 72, mode, 0, energy, 1,
                new BodyModel().snapshot().parts(), survival);
    }
}
