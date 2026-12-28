package io.github.safedecimal.decayingaftermath.medical;

import io.github.safedecimal.decayingaftermath.compat.MedicalCollapsePolicy;
import io.github.safedecimal.decayingaftermath.compat.MedicalVisualNetwork;
import io.github.safedecimal.decayingaftermath.compat.MedicalVisualPayload;
import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class AmputationAndVoxelTest {
    @Test void aHitMissingAnAmputatedHandDoesNotCountAsASecondCriticalTrauma() {
        var body = new BodyModel();
        assertTrue(body.amputate(BodyPart.RIGHT_ARM, 2));
        body.adminSetMode(BodySnapshot.Mode.LAST_STANDING);
        body.acuteTrauma(() -> body.damage(BodyPart.RIGHT_ARM, 1, DamageKind.BLUNT, TorsoRegion.UNKNOWN, LimbState.END));
        assertEquals(BodySnapshot.Mode.LAST_STANDING, body.mode());
        body.damage(BodyPart.RIGHT_ARM, 1, DamageKind.BLUNT, TorsoRegion.UNKNOWN, LimbState.LOWER);
        assertEquals(BodySnapshot.Mode.DEAD, body.mode());
    }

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

    @Test void partialAmputationKeepsTheProximalSegmentsAndRejectsHitsToMissingParts() {
        BodyModel body=new BodyModel();
        assertTrue(body.amputate(BodyPart.RIGHT_ARM,2));
        var arm=body.snapshot().part(BodyPart.RIGHT_ARM);
        assertEquals(new LimbState(2,0),arm.limb());
        assertFalse(arm.amputated());
        assertEquals(10/12f,arm.integrity(),.00001f);
        assertFalse(arm.limb().canGrip());
        assertEquals(arm,body.snapshot().part(BodyPart.RIGHT_ARM));

        body.damage(BodyPart.RIGHT_ARM,12,DamageKind.PUNCTURE,TorsoRegion.UNKNOWN,LimbState.END);
        assertEquals(arm,body.snapshot().part(BodyPart.RIGHT_ARM),"a hit on the missing hand must not damage the remnant");
        body.damage(BodyPart.RIGHT_ARM,12,DamageKind.BLUNT,TorsoRegion.UNKNOWN,LimbState.JOINT);
        assertTrue(body.snapshot().part(BodyPart.RIGHT_ARM).fractured());
        assertFalse(body.canGrip(BodyPart.RIGHT_ARM));

        int encoded=MedicalVisualNetwork.flagsFor(body.snapshot()).get(BodyPart.RIGHT_ARM.ordinal());
        assertEquals(body.snapshot().part(BodyPart.RIGHT_ARM).limb(),MedicalVisualPayload.limb(encoded));
        assertTrue(body.amputate(BodyPart.RIGHT_ARM,1));
        assertEquals(1,body.snapshot().part(BodyPart.RIGHT_ARM).limb().retained());
        assertTrue(body.amputate(BodyPart.RIGHT_ARM,0));
        assertTrue(body.snapshot().part(BodyPart.RIGHT_ARM).amputated());
    }

    @Test void partialLimbIntegrityCannotHealPastTheRemainingLength() {
        var base=new BodyModel().snapshot();
        var parts=base.parts();
        parts[BodyPart.LEFT_LEG.ordinal()]=parts[BodyPart.LEFT_LEG.ordinal()].withLimb(new LimbState(2,0));
        var loaded=BodyModel.restore(base.withParts(parts));
        assertEquals(10/12f,loaded.snapshot().part(BodyPart.LEFT_LEG).integrity(),.00001f);
        loaded.adminSetPart(BodyPart.LEFT_LEG,"integrity",1);
        assertEquals(10/12f,loaded.snapshot().part(BodyPart.LEFT_LEG).integrity(),.00001f);
        for(int i=0;i<6000;i++)loaded.tick(BodyEnvironment.temperate(false,false));
        assertTrue(loaded.snapshot().part(BodyPart.LEFT_LEG).integrity()<=10/12f);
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
    void voxelAtlasUsesVariedBloodPixelsInsteadOfARepeatingCheckerOnWounds() throws Exception {
        var resource = getClass().getClassLoader().getResourceAsStream("assets/abjection/textures/entity/medical_voxels.png");
        assertNotNull(resource);
        BufferedImage atlas;
        try (resource) { atlas = ImageIO.read(resource); }
        assertNotNull(atlas);
        int[][] wounds = {{64, 6, 3}, {72, 7, 3}, {80, 4, 3}, {88, 4, 3}};
        for (int[] wound : wounds) {
            var colors = new java.util.HashSet<Integer>();
            int transparent = 0;
            for (int y = 0; y < wound[2]; y++) for (int x = 0; x < wound[1]; x++) {
                int argb = atlas.getRGB(wound[0] + x, 32 + y);
                if ((argb >>> 24) == 0) transparent++;
                else colors.add(argb);
            }
            assertTrue(colors.size() >= 3, "each wound needs varied dark, mid and bright blood tones");
            assertTrue(transparent > 0, "wounds need an irregular silhouette instead of filling a checker-sized rectangle");
        }
    }
}
