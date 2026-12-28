package io.github.safedecimal.decayingaftermath.medical;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class MedicalExtensionTest {
    @Test void superficialWoundsDoNotFractureBonesOrAffectDeadPlayers() {
        var body = new BodyModel();
        var arm = BodyPart.LEFT_ARM;
        var before = body.snapshot().part(arm);
        assertFalse(body.surfaceInjury(arm, Float.NaN, DamageKind.CUT));
        assertEquals(before, body.snapshot().part(arm));
        assertTrue(body.surfaceInjury(arm, 10f, DamageKind.CUT));
        var wound = body.snapshot().part(arm);
        assertTrue(wound.openWound());
        assertTrue(wound.bleeding() > 0);
        assertFalse(wound.fractured());
        body.kill();
        assertFalse(body.surfaceInjury(arm, 1f, DamageKind.CUT));
    }

    @Test void poseChangesDoNotAffectTheSaveAndEndOnReset() {
        var body = new BodyModel();
        body.hideInPose(BodyPart.RIGHT_ARM);
        assertEquals(LimbState.ABSENT, body.posePart(BodyPart.RIGHT_ARM));
        assertTrue(body.posePart(BodyPart.LEFT_ARM).canGrip());
        assertTrue(BodyModel.restore(body.snapshot()).posePart(BodyPart.RIGHT_ARM).canGrip());
        body.reset();
        assertTrue(body.posePart(BodyPart.RIGHT_ARM).canGrip());
    }
}
