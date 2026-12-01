package io.github.safedecimal.decayingaftermath.medical;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class LobotomyTest {
    @Test void headOnlyOneOffProcedureTradesNeuralFunctionForImmediateMoodRelief() {
        var body = new BodyModel();
        body.survival().mental().adminSetDepression(DepressionType.MELANCHOLIC);
        assertFalse(body.treat(BodyPart.TORSO, TreatmentKind.LOBOTOMY, 1));
        assertFalse(body.treat(BodyPart.HEAD, TreatmentKind.LOBOTOMY, .5f));
        assertFalse(body.lobotomized());
        assertTrue(body.treat(BodyPart.HEAD, TreatmentKind.LOBOTOMY, 1));
        assertEquals(DepressionType.NONE, body.snapshot().survival().depression());
        assertEquals(.84f, body.snapshot().brainHealth());
        assertTrue(body.lobotomized());
        assertFalse(body.treat(BodyPart.HEAD, TreatmentKind.LOBOTOMY, 1));
        var restored = BodyModel.restoreState(body.saveState());
        assertTrue(restored.lobotomized());
        assertFalse(restored.treat(BodyPart.HEAD, TreatmentKind.LOBOTOMY, 1));
        assertTrue(body.reviveWithTotem().lobotomized());
        assertFalse(body.respawnAfterDeath().lobotomized());
    }
}
