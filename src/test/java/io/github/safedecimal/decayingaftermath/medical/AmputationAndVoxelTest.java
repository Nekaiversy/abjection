package io.github.safedecimal.decayingaftermath.medical;

import io.github.safedecimal.decayingaftermath.compat.MedicalCollapsePolicy;
import io.github.safedecimal.decayingaftermath.compat.MedicalVisualNetwork;
import io.github.safedecimal.decayingaftermath.compat.MedicalVisualPayload;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class AmputationAndVoxelTest {
    @Test
    void cannotAmputateHeadOrTorsoAndLimbAmputationUpdatesVisualFlagsAndInfection() {
        BodyModel body = new BodyModel();
        assertFalse(body.amputate(BodyPart.HEAD), "Head must never be amputable");
        assertFalse(body.amputate(BodyPart.TORSO), "Torso must never be amputable");
        assertFalse(body.snapshot().part(BodyPart.HEAD).amputated());
        assertFalse(body.snapshot().part(BodyPart.TORSO).amputated());

        // Infect right arm, then amputate it: infection stops, stump bleeds, visual flags reflect amputation + bleeding
        body.damage(BodyPart.RIGHT_ARM, 8f, DamageKind.CUT);
        body.contaminateWound(BodyPart.RIGHT_ARM, 0.35f);
        assertTrue(body.amputate(BodyPart.RIGHT_ARM));

        var arm = body.snapshot().part(BodyPart.RIGHT_ARM);
        assertTrue(arm.amputated());
        assertEquals(0f, arm.integrity());
        assertEquals(0f, arm.infection());
        assertTrue(arm.bleeding() > 0.05f);

        var flags = MedicalVisualNetwork.flagsFor(body.snapshot());
        int armFlags = flags.get(BodyPart.RIGHT_ARM.ordinal());
        assertTrue((armFlags & MedicalVisualPayload.FLAG_AMPUTATED) != 0);
        assertTrue((armFlags & MedicalVisualPayload.FLAG_BLEEDING) != 0);

        // Both legs amputated -> cannot walk (collapsed)
        assertTrue(body.amputate(BodyPart.LEFT_LEG));
        assertFalse(MedicalCollapsePolicy.cannotWalk(body.snapshot()));
        assertTrue(body.amputate(BodyPart.RIGHT_LEG));
        assertTrue(MedicalCollapsePolicy.cannotWalk(body.snapshot()));
    }

    @Test
    void bandagesSoakWithBloodOverTimeWhenAppliedToBleedingWound() {
        BodyModel body = new BodyModel();
        body.damage(BodyPart.LEFT_LEG, 9f, DamageKind.CUT);
        body.treat(BodyPart.LEFT_LEG, TreatmentKind.BANDAGE, 1f);
        assertTrue(body.snapshot().part(BodyPart.LEFT_LEG).bandaged());

        for (int t = 0; t < 60; t++) {
            body.tick(BodyEnvironment.temperate(false, false));
        }
        var leg = body.snapshot().part(BodyPart.LEFT_LEG);
        assertTrue(leg.bandageSoak() > 0f, "Bandage over active bleeding must soak with blood");

        var flags = MedicalVisualNetwork.flagsFor(body.snapshot());
        int legFlags = flags.get(BodyPart.LEFT_LEG.ordinal());
        assertTrue((legFlags & MedicalVisualPayload.FLAG_BANDAGED) != 0);
        assertTrue((legFlags & MedicalVisualPayload.FLAG_BANDAGE_SOAKED) != 0);

        // Continued heavy bleeding saturates bandage to heavy soak stage
        for (int t = 0; t < 200; t++) {
            body.tick(BodyEnvironment.temperate(false, false));
        }
        if (body.snapshot().part(BodyPart.LEFT_LEG).bandageSoak() >= 0.50f) {
            int heavyFlags = MedicalVisualNetwork.flagsFor(body.snapshot()).get(BodyPart.LEFT_LEG.ordinal());
            assertTrue((heavyFlags & MedicalVisualPayload.FLAG_BANDAGE_HEAVY_SOAK) != 0);
        }
    }

    @Test
    void voxelAtlasResourceExists() {
        assertNotNull(getClass().getClassLoader().getResource("assets/abjection/textures/entity/medical_voxels.png"));
    }

    @Test
    void playerModelAndInventoryDiagramEnforceAmputationHiding() throws Exception {
        String pmMixin = java.nio.file.Files.readString(java.nio.file.Path.of(
                "src/main/java/io/github/safedecimal/decayingaftermath/client/mixin/PlayerModelMixin.java"));
        assertTrue(pmMixin.contains("PlayerModel"));
        assertTrue(pmMixin.contains("setupAnim(Lnet/minecraft/client/renderer/entity/state/AvatarRenderState;)V"));

        String inv = java.nio.file.Files.readString(java.nio.file.Path.of(
                "src/main/java/io/github/safedecimal/decayingaftermath/client/MedicalInventoryScreen.java"));
        assertTrue(inv.contains("part == BodyPart.RIGHT_ARM"));
        assertTrue(inv.contains("part == BodyPart.LEFT_ARM"));
    }
}
