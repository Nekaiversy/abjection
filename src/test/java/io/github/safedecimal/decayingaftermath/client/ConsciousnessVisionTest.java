package io.github.safedecimal.decayingaftermath.client;

import io.github.safedecimal.decayingaftermath.medical.BodyModel;
import io.github.safedecimal.decayingaftermath.medical.BodySnapshot;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ConsciousnessVisionTest {
    @Test void lowConsciousnessMakesTheDarkWindowsLongerAndDarker() {
        assertEquals(0, ConsciousnessVision.pulse(.9, 2.4));
        assertTrue(ConsciousnessVision.pulse(.9, 3) > ConsciousnessVision.pulse(.3, 3));
        assertEquals(0, ConsciousnessVision.pulse(.3, 4.35));
        assertTrue(ConsciousnessVision.pulse(.9, 4.35) > .3);
        assertEquals(0, ConsciousnessVision.pulse(.9, 5.5));
        assertEquals(0, ConsciousnessVision.pulse(0, 3));
    }

    @Test void moderateThenSevereBlurYieldsToRecoveryAndBlackoutGlimpses() {
        var vision = new ConsciousnessVision();
        var effects = new ArrayList<Identifier>();
        for (int tick = 0; tick < 30; tick++) vision.advance(body(.55f), false, .05);
        vision.request(effects, 0);
        assertEquals(List.of(Identifier.parse("abjection:consciousness_drift")), effects);
        effects.clear();
        for (int tick = 0; tick < 30; tick++) vision.advance(body(.24f), false, .05);
        vision.request(effects, 0);
        assertEquals(List.of(Identifier.parse("abjection:unconscious_vision")), effects);
        effects.clear();
        vision.advance(body(.24f), true, .05);
        vision.request(effects, 0);
        assertTrue(effects.isEmpty());
        vision.request(effects, .1);
        assertEquals(List.of(Identifier.parse("abjection:unconscious_vision")), effects);
    }

    private static BodySnapshot body(float consciousness) {
        return new BodySnapshot(1, 1, 1, 0, 0, 72, BodySnapshot.Mode.CONSCIOUS, 1,
                1, consciousness, new BodyModel().snapshot().parts());
    }
}
