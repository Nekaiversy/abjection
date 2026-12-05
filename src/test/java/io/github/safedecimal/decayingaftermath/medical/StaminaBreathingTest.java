package io.github.safedecimal.decayingaftermath.medical;

import java.util.HashSet;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class StaminaBreathingTest {
    private static BodySnapshot body(float energy, float oxygen) {
        return new BodySnapshot(1, 1, oxygen, 0, 0, 72, BodySnapshot.Mode.CONSCIOUS,
                1, energy, 1, new BodyModel().snapshot().parts());
    }

    @Test void restedPlayersAndWalkingDoNotPant() {
        var breathing = new StaminaBreathing();
        var healthy = body(1, 1);
        for (int tick = 0; tick < 1200; tick++) assertNull(breathing.tick(healthy, true, false, true));
        assertNull(breathing.intensity());
        assertEquals(0, breathing.exertion());
    }

    @Test void sprintProgressesThroughThreeLevelsAndRestReturnsToSilence() {
        var breathing = new StaminaBreathing();
        var runner = new BodyModel();
        var levels = new HashSet<StaminaBreathing.Intensity>();
        // Slower ground-sprint depletion needs a sustained run to reach near-empty reserves.
        for (int tick = 0; tick < 3200; tick++) {
            runner.tick(true,true);
            var breath = breathing.tick(runner.snapshot(), true, true, true);
            if (breath != null) levels.add(breath.intensity());
        }
        assertEquals(3, levels.size());
        assertEquals(StaminaBreathing.Intensity.HEAVY, breathing.intensity());
        assertTrue(runner.snapshot().energy()<=BreathingThresholds.HEAVY_ENERGY);
        // Recover the same body instead of substituting a fully rested fixture.
        for (int tick = 0; tick < 800; tick++) {
            runner.tick(false,false);
            breathing.tick(runner.snapshot(), false, false, true);
        }
        assertEquals(1f,runner.snapshot().energy(),.0001f);
        assertNull(breathing.intensity());
        assertEquals(0, breathing.exertion());
        assertNull(breathing.tick(runner.snapshot(), false, false, true));
    }

    @Test void depletedReservesKeepBreathingAfterThePlayerStops() {
        var breathing = new StaminaBreathing();
        var exhausted = body(.1f, 1);
        assertEquals(StaminaBreathing.Intensity.HEAVY,
                breathing.tick(exhausted, false, false, true).intensity());
        for (int tick = 0; tick < 1200; tick++) breathing.tick(exhausted, false, false, true);
        assertEquals(StaminaBreathing.Intensity.HEAVY, breathing.intensity());
    }

    @Test void actualClipDurationPreventsOverlapAndPhasesAlternate() {
        var breathing = new StaminaBreathing();
        var exhausted = body(.1f, 1);
        assertEquals(StaminaBreathing.Phase.INHALE,
                breathing.tick(exhausted, false, false, true).phase());
        breathing.played(37);
        for (int tick = 0; tick < 38; tick++) assertNull(breathing.tick(exhausted, false, false, true));
        assertEquals(StaminaBreathing.Phase.EXHALE,
                breathing.tick(exhausted, false, false, true).phase());
    }

    @Test void disabledOrUnconsciousPlayersResetWithoutAccumulatingPendingBreaths() {
        var breathing = new StaminaBreathing();
        var exhausted = body(.1f, 1);
        assertNotNull(breathing.tick(exhausted, true, true, true));
        assertNull(breathing.tick(exhausted, true, true, false));
        assertEquals(0, breathing.exertion());
        assertNull(breathing.intensity());
        assertEquals(0, breathing.waitTicks());
        var unconscious = new BodySnapshot(1, 1, 1, 0, 0, 72, BodySnapshot.Mode.UNCONSCIOUS,
                0, .1f, .2f, exhausted.parts());
        assertNull(breathing.tick(unconscious, true, true, true));
        assertNull(breathing.intensity());
    }

    @Test void voiceIsStableAcrossRespawnReconnectAndSwitchingBackFromFemale() {
        var player = UUID.fromString("95c03283-568b-48bb-b407-675a46cdd57e");
        String male = PlayerVoice.forPlayer(player, false);
        assertTrue(PlayerVoice.MALE.contains(male));
        for (int repeat = 0; repeat < 100; repeat++) {
            assertEquals(PlayerVoice.FEMALE, PlayerVoice.forPlayer(player, true));
            assertEquals(male, PlayerVoice.forPlayer(UUID.fromString(player.toString()), false));
        }
        var voices = new HashSet<String>();
        for (int index = 0; index < 1000; index++) voices.add(PlayerVoice.forPlayer(new UUID(0, index), false));
        assertEquals(new HashSet<>(PlayerVoice.MALE), voices);
    }
}
