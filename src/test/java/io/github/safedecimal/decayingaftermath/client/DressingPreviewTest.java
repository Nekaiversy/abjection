package io.github.safedecimal.decayingaftermath.client;

import io.github.safedecimal.decayingaftermath.compat.MedicalVisualPayload;
import io.github.safedecimal.decayingaftermath.medical.BodyPart;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class DressingPreviewTest {
    @Test void fullDressingUsesCrossedStripsAndTheSameTuckedEndAsTheAvatar() {
        for (var part : BodyPart.values()) {
            var model=MedicalBodyVoxelLayer.dressing(part,false,0,4);
            for (int i=0;i<4;i++) {
                var strip=model.getChild("wrap_"+i);
                assertFalse(strip.isEmpty());
                assertEquals(0,strip.x);
                assertEquals(0,strip.z);
                assertTrue(Math.abs(strip.y)<=4);
                assertTrue(i%2==0?strip.zRot>0:strip.zRot<0);
            }
            assertEquals(part.isLimb(),model.hasChild("tail"));
        }
    }

    @Test void partialDressingDoesNotRevealUnwoundLayers() {
        for(int strips=1;strips<=3;strips++) {
            var model=MedicalBodyVoxelLayer.dressing(BodyPart.LEFT_ARM,true,1,strips);
            assertTrue(model.hasChild("wrap_"+(strips-1)));
            assertFalse(model.hasChild("wrap_"+strips));
            assertFalse(model.hasChild("tail"));
        }
    }

    @Test void skinCentredDressingFitsAvatarJointsForBothSkinWidths() {
        for (var part : BodyPart.values()) {
            float expected = part == BodyPart.HEAD ? -5.4f : part == BodyPart.TORSO ? 2.5f
                    : part.isArm() ? 2.2f : 3.2f;
            for (boolean slim : new boolean[]{false,true}) {
                var model=MedicalBodyVoxelLayer.dressing(part,slim,0,4);
                assertEquals(expected, model.getChild("wrap_0").y + MedicalBodyVoxelLayer.jointToCenter(part), 1e-5);
                if (part.isArm()) assertEquals((slim ? 3 : 4)*.42f, model.getChild("tail").x, 1e-5);
            }
        }
    }

    @Test void heavySoakingTakesPriorityOverPartialSoaking() {
        int flags=MedicalVisualPayload.FLAG_BANDAGED;
        assertEquals(0,MedicalBodyVoxelLayer.soakStage(flags));
        flags|=MedicalVisualPayload.FLAG_BANDAGE_SOAKED;
        assertEquals(1,MedicalBodyVoxelLayer.soakStage(flags));
        flags|=MedicalVisualPayload.FLAG_BANDAGE_HEAVY_SOAK;
        assertEquals(2,MedicalBodyVoxelLayer.soakStage(flags));
    }
}
