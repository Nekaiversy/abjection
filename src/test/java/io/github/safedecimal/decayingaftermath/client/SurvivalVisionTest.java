package io.github.safedecimal.decayingaftermath.client;

import io.github.safedecimal.decayingaftermath.medical.BodyModel;
import io.github.safedecimal.decayingaftermath.medical.BodySnapshot;
import io.github.safedecimal.decayingaftermath.medical.DepressionType;
import io.github.safedecimal.decayingaftermath.medical.SurvivalSnapshot;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class SurvivalVisionTest {
    @Test void heatAndExhaustionIndependentlyPixelateWithoutBlur() {
        assertEquals(List.of(), effects(37, 1, 1, 300, DepressionType.NONE, BodySnapshot.Mode.CONSCIOUS));
        assertEquals(List.of(SurvivalVision.PIXELS), effects(38.5f, 1, 1, 300, DepressionType.NONE, BodySnapshot.Mode.CONSCIOUS));
        assertEquals(List.of(SurvivalVision.PIXELS), effects(37, .40f, 1, 300, DepressionType.NONE, BodySnapshot.Mode.CONSCIOUS));
        assertEquals(List.of(SurvivalVision.STRONG_PIXELS), effects(42, .10f, 1, 300, DepressionType.NONE, BodySnapshot.Mode.CONSCIOUS));
    }

    @Test void depletedAirOrOxygenAddsBlurAndDepressionCanStack() {
        assertEquals(List.of(SurvivalVision.AIR_BLUR, SurvivalVision.STRONG_PIXELS),
                effects(37, 1, 1, 0, DepressionType.NONE, BodySnapshot.Mode.CONSCIOUS));
        assertEquals(List.of(SurvivalVision.DEPRESSION, SurvivalVision.AIR_BLUR, SurvivalVision.PIXELS),
                effects(37, 1, .60f, 300, DepressionType.SEASONAL, BodySnapshot.Mode.CONSCIOUS));
        assertEquals(List.of(SurvivalVision.DEPRESSION),
                effects(37, 1, 1, 300, DepressionType.SEASONAL, BodySnapshot.Mode.CONSCIOUS));
        assertEquals(List.of(), effects(42, .2f, .1f, 0, DepressionType.SEASONAL, BodySnapshot.Mode.UNCONSCIOUS));
    }

    private static List<Identifier> effects(float temperature, float energy, float oxygen, int air, DepressionType depression,
            BodySnapshot.Mode mode) {
        var survival = new SurvivalSnapshot(1, 1, temperature, 0, 0, 1, 1, 0, 0, 0, 0, 0, 1, 0, 0,
                75, 0, 0, 1, depression, 0, 0, 0, 0);
        var body = new BodySnapshot(1, 1, oxygen, 0, 0, 72, mode, 0, energy, 1,
                new BodyModel().snapshot().parts(), survival);
        var effects = new ArrayList<Identifier>();
        SurvivalVision.append(effects, body, air, 300);
        return effects;
    }
}
