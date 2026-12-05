package io.github.safedecimal.decayingaftermath.client;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class BreathVisualStateTest {
    @Test void followsActualClipDurationsAndAlternatingPhases() {
        var state = new BreathVisualState();
        assertEquals(-1f, state.phase());
        state.start(1, 10);
        state.advance(.25f);
        assertEquals(.25f, state.phase(), .0001f);
        state.advance(.25f);
        assertEquals(.5f, state.phase());
        state.advance(.4f);
        assertEquals(.5f, state.phase());
        state.start(2, 8);
        assertEquals(.5f, state.phase());
        state.advance(.2f);
        assertEquals(.75f, state.phase(), .0001f);
        state.advance(.2f);
        assertEquals(1f, state.phase());
    }

    @Test void injuryCancellationAndMissingFurtherClipsClearModulation() {
        var state = new BreathVisualState();
        state.start(1, 10);
        state.start(0, 666);
        assertEquals(-1f, state.phase());
        state.start(1, 10);
        state.advance(2f);
        assertEquals(-1f, state.phase());
    }

    @Test void resetDropsPhaseBetweenWorlds() {
        SurvivalVision.voiceClip(1, 10);
        assertEquals(0f, SurvivalVision.breathPhase());
        SurvivalVision.reset();
        assertEquals(-1f, SurvivalVision.breathPhase());
        assertEquals(0f, SurvivalVision.currentValues().pixelAmount());
    }
}
