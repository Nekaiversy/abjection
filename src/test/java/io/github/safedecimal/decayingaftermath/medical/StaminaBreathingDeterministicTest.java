package io.github.safedecimal.decayingaftermath.medical;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class StaminaBreathingDeterministicTest {
    private static BodySnapshot body(float energy, float oxygen) {
        return body(energy, oxygen, 0, BodySnapshot.Mode.CONSCIOUS, false, 0);
    }

    private static BodySnapshot body(float energy, float oxygen, float encumbrance,
            BodySnapshot.Mode mode, boolean sleeping, int cardiacTicks) {
        var survival = new SurvivalSnapshot(1, 1, 37, 0, 0, 1, 1, 0, 0, 0,
                0, 0, 1, encumbrance);
        return new BodySnapshot(1, 1, oxygen, 0, 0, 72, mode, 1, energy, 1,
                new BodyModel().snapshot().parts(), survival, null, cardiacTicks, 1, sleeping, 0);
    }

    @Test
    void sprintTracksEffortWithoutInventingHeavyBreathingAtFullReserves() {
        var breathing = new StaminaBreathing();
        var healthy = body(1, 1);
        assertEquals(0.0025f, exertionAfterTicks(breathing, healthy, 1), 0.000001f);
        for (int tick = 1; tick < 400; tick++) breathing.tick(healthy, true, true, true);
        assertEquals(1f, breathing.exertion(), 0.000001f);
        assertNull(breathing.intensity(),"A timer cannot upgrade a full reserve to heavy breathing");

        var unencumbered = new StaminaBreathing();
        var encumbered = new StaminaBreathing();
        for (int tick = 0; tick < 100; tick++) {
            unencumbered.tick(body(1, 1), true, true, true);
            encumbered.tick(body(1, 1, 2, BodySnapshot.Mode.CONSCIOUS, false, 0), true, true, true);
        }
        assertTrue(encumbered.exertion() > unencumbered.exertion());
    }

    private static float exertionAfterTicks(StaminaBreathing breathing, BodySnapshot body, int ticks) {
        for (int tick = 0; tick < ticks; tick++) breathing.tick(body, true, true, true);
        return breathing.exertion();
    }

    @Test
    void reserveAndOxygenStrainKeepBreathingEvenWhenStationary() {
        var depletedReserve = new StaminaBreathing();
        var reserveBreath = depletedReserve.tick(body(0.1f, 1), false, false, true);
        assertNotNull(reserveBreath);
        assertEquals(StaminaBreathing.Intensity.HEAVY, reserveBreath.intensity());
        for (int tick = 0; tick < 300; tick++) depletedReserve.tick(body(0.1f, 1), false, false, true);
        assertEquals(StaminaBreathing.Intensity.HEAVY, depletedReserve.intensity());
        assertEquals(0, depletedReserve.exertion(), 0.000001f);

        var lowOxygen = new StaminaBreathing();
        assertEquals(StaminaBreathing.Intensity.HEAVY,
                lowOxygen.tick(body(1, 0.1f), false, false, true).intensity());
        assertEquals(0, lowOxygen.exertion(), 0.000001f);
    }

    @Test
    void cadenceUsesIntensityIntervalsAndAlternatesBreathPhases() {
        var breathing = new StaminaBreathing();
        var intervals = new ArrayList<Integer>();
        var phases = new ArrayList<StaminaBreathing.Phase>();
        var levels = new HashSet<StaminaBreathing.Intensity>();
        int previousTick = -1;

        for (int tick = 0; tick < 800; tick++) {
            float energy=tick<250?.7f:tick<500?.4f:.1f;
            var breath = breathing.tick(body(energy, 1), true, true, true);
            if (breath == null) continue;
            if (previousTick >= 0) {
                int interval = tick - previousTick;
                intervals.add(interval);
                assertTrue(interval >= minimumInterval(breath.intensity()),
                        "Breaths overlap the " + breath.intensity() + " cadence at tick " + tick);
            }
            previousTick = tick;
            phases.add(breath.phase());
            levels.add(breath.intensity());
        }

        assertTrue(levels.containsAll(List.of(StaminaBreathing.Intensity.LIGHT,
                StaminaBreathing.Intensity.MEDIUM, StaminaBreathing.Intensity.HEAVY)));
        assertTrue(intervals.contains(21), "Light breathing should use its 21-tick interval");
        assertTrue(intervals.contains(15), "Medium breathing should use its 15-tick interval");
        assertTrue(intervals.contains(10), "Heavy breathing should use its 10-tick interval");
        for (int index = 0; index < phases.size(); index++) {
            assertEquals(index % 2 == 0 ? StaminaBreathing.Phase.INHALE : StaminaBreathing.Phase.EXHALE,
                    phases.get(index));
        }
    }

    private static int minimumInterval(StaminaBreathing.Intensity intensity) {
        return switch (intensity) {
            case LIGHT -> 21;
            case MEDIUM -> 15;
            case HEAVY -> 10;
        };
    }

    @Test
    void clipDurationCooldownPreventsOverlapAndIsBoundedTo200Ticks() {
        var breathing = new StaminaBreathing();
        var exhausted = body(0.1f, 1);
        var first = breathing.tick(exhausted, false, false, true);
        assertNotNull(first);
        assertEquals(StaminaBreathing.Phase.INHALE, first.phase());
        breathing.played(37);
        assertEquals(39, breathing.waitTicks());

        for (int tick = 1; tick < 39; tick++) {
            assertNull(breathing.tick(exhausted, false, false, true), "Clip overlapped on cooldown tick " + tick);
        }
        var next = breathing.tick(exhausted, false, false, true);
        assertNotNull(next);
        assertEquals(StaminaBreathing.Phase.EXHALE, next.phase());

        breathing.played(0);
        assertEquals(10, breathing.waitTicks());
        breathing.played(201);
        assertEquals(202, breathing.waitTicks());
    }

    @Test
    void restingReducesExertionAndEventuallyReturnsHealthyPlayerToSilence() {
        var breathing = new StaminaBreathing();
        var healthy = body(1, 1);
        for (int tick = 0; tick < 500; tick++) breathing.tick(body(.1f,1), true, true, true);
        float beforeRest = breathing.exertion();
        float beforeRestReserveWait = breathing.waitTicks();

        for (int tick = 0; tick < 1_000; tick++) breathing.tick(healthy, false, false, true);
        assertTrue(breathing.exertion() < beforeRest);
        assertEquals(0, breathing.exertion(), 0.000001f);
        assertEquals(0, breathing.waitTicks());
        assertNull(breathing.intensity());
        assertNull(breathing.tick(healthy, false, false, true));
        assertTrue(beforeRestReserveWait >= 0);
    }

    @Test
    void disabledSleepingUnconsciousAndCardiacArrestStatesResetAllBreathingState() {
        var healthy = body(1, 1);
        var gates = List.of(
                new Gate("disabled", healthy, false),
                new Gate("unconscious", body(0.1f, 1, 0, BodySnapshot.Mode.UNCONSCIOUS, false, 0), true),
                new Gate("sleeping", body(0.1f, 1, 0, BodySnapshot.Mode.CONSCIOUS, true, 0), true),
                new Gate("cardiac arrest", body(0.1f, 1, 0, BodySnapshot.Mode.CONSCIOUS, false, -1), true));

        for (Gate gate : gates) {
            var breathing = new StaminaBreathing();
            assertNotNull(breathing.tick(body(0.1f, 1), true, true, true));
            assertNull(breathing.tick(gate.body(), true, true, gate.allowed()), gate.name());
            assertEquals(0, breathing.exertion(), gate.name());
            assertNull(breathing.intensity(), gate.name());
            assertEquals(0, breathing.waitTicks(), gate.name());
        }
    }

    private record Gate(String name, BodySnapshot body, boolean allowed) {}

    @Test void intensityBoundariesMatchTheVisualReserveBoundariesInBothDirections() {
        for(float energy:new float[]{1,.76f,.75f,.60f,.45f,.449f,.30f,.121f,.12f,.05f}) {
            var b=new StaminaBreathing();
            b.tick(body(energy,1),false,false,true);
            var expected=energy<=.12f?StaminaBreathing.Intensity.HEAVY
                    :energy<.45f?StaminaBreathing.Intensity.MEDIUM
                    :energy<=.75f?StaminaBreathing.Intensity.LIGHT:null;
            assertEquals(expected,b.intensity(),"energy="+energy);
            b.tick(body(1,1),false,false,true);
            assertNull(b.intensity(),"Recovery cannot retain medium over clear vision");
        }
        var b=new StaminaBreathing();
        b.tick(body(1,.639f),false,false,true);
        assertEquals(StaminaBreathing.Intensity.MEDIUM,b.intensity());
        b.tick(body(1,.64f),false,false,true);
        assertNull(b.intensity());
    }
}
