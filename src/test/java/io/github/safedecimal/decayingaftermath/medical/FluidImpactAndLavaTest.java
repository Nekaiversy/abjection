package io.github.safedecimal.decayingaftermath.medical;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class FluidImpactAndLavaTest {
    @Test
    void safeCliffDiveIntoDeepWaterHasNoTraumaWhileHighFallsInjureAndKill() {
        var safeDive = FluidImpactTrauma.assessWaterImpact(6.0, 0.8, 4);
        assertFalse(safeDive.hasTrauma());

        var puddleJump = FluidImpactTrauma.assessWaterImpact(24.0, 1.4, 1);
        assertTrue(puddleJump.hasTrauma(), "1-block MLG water puddle must not prevent high-fall trauma");
        assertTrue(puddleJump.fallDamageEquivalent() > 14f);

        var deepHighFall = FluidImpactTrauma.assessWaterImpact(28.0, 1.6, 5);
        assertTrue(deepHighFall.hasTrauma());
        assertTrue(deepHighFall.lungCollapse() > 0f);
        assertTrue(deepHighFall.torsoInternalBleed() > 0f);

        BodyModel bridgeFall = new BodyModel();
        var goldenGate = FluidImpactTrauma.assessWaterImpact(72.0, 2.5, 6);
        bridgeFall.applyWaterImpact(goldenGate);
        assertNotEquals(BodySnapshot.Mode.CONSCIOUS, bridgeFall.mode(),
                "Extreme ~70m water impact must cause critical/fatal trauma, not keep player healthy");
    }

    @Test
    void lavaImmersionKillsInSecondsNotInstantAndNotMinutes() {
        BodyModel body = new BodyModel();
        body.setLavaImmersion(true);

        // First 1 second (20 ticks): severe burns and pain, NOT an instant 1-tick death.
        for (int t = 0; t < 20; t++) {
            body.applyLavaImmersion(0.34f, true);
            if (t % 10 == 0) body.applyLavaImmersion(4.0f * 2.2f, true);
            body.tick(BodyEnvironment.temperate(false, false));
        }
        assertNotEquals(BodySnapshot.Mode.DEAD, body.mode(), "Lava must not kill on the very first second");

        // Within ~10 seconds total (200 ticks total), continuous lava immersion must be fatal.
        for (int t = 20; t < 200 && body.mode() != BodySnapshot.Mode.DEAD; t++) {
            body.applyLavaImmersion(0.34f, true);
            if (t % 10 == 0) body.applyLavaImmersion(4.0f * 2.2f, true);
            body.tick(BodyEnvironment.temperate(false, false));
        }
        assertEquals(BodySnapshot.Mode.DEAD, body.mode(),
                "Continuous lava immersion must kill within ~6-10 seconds, not minutes");
    }
}
