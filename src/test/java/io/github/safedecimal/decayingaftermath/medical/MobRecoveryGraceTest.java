package io.github.safedecimal.decayingaftermath.medical;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class MobRecoveryGraceTest {
    @Test void introIsProtectedAndHeartbeatRecoveryCanRemainLyingButTargetable() {
        var grace = new MobRecoveryGrace();
        grace.observe(0, true, true, false);
        assertTrue(grace.ignoreTarget(0, true, true, false));
        assertTrue(grace.blockMobHit(0, true, true, false));
        grace.observe(240, true, true, false);
        // Server passes no target exemption for the lying post-intro recovery state.
        assertFalse(grace.ignoreTarget(240, false, true, false));
        assertFalse(grace.blockMobHit(240, false, true, false));
    }

    @Test void escapeGraceStartsOnActualStandingAndExpiresAfterExactlyTwoSeconds() {
        var grace = new MobRecoveryGrace();
        grace.observe(0, true, true, false);
        grace.observe(400, true, true, false);
        grace.observe(450, false, true, false);
        for (long tick = 450; tick < 490; tick++) {
            grace.observe(tick, false, true, false);
            assertTrue(grace.ignoreTarget(tick, false, true, false));
            assertTrue(grace.blockMobHit(tick, false, true, false));
        }
        assertFalse(grace.ignoreTarget(490, false, true, false));
        assertFalse(grace.blockMobHit(490, false, true, false));
    }

    @Test void healthyJoinsAndExemptOrDeadPlayersDoNotAcquireAGraceWindow() {
        var grace = new MobRecoveryGrace();
        grace.observe(0, false, true, false);
        assertFalse(grace.ignoreTarget(0, false, true, false));
        grace.observe(1, true, true, false);
        grace.observe(2, false, true, true);
        grace.observe(3, false, true, false);
        assertFalse(grace.ignoreTarget(3, false, true, false));
        grace.observe(4, true, true, false);
        grace.observe(5, false, false, false);
        assertFalse(grace.blockMobHit(5, true, false, false));
        grace.observe(6, false, true, false);
        assertFalse(grace.ignoreTarget(6, false, true, false));
    }

    @Test void aSecondRealCollapseRearmsANewWindowWithoutSlidingTheFirstForever() {
        var grace = new MobRecoveryGrace();
        grace.observe(0, true, true, false);
        grace.observe(10, false, true, false);
        grace.observe(49, false, true, false);
        assertFalse(grace.ignoreTarget(50, false, true, false));
        grace.observe(60, true, true, false);
        grace.observe(80, false, true, false);
        assertTrue(grace.ignoreTarget(119, false, true, false));
        assertFalse(grace.ignoreTarget(120, false, true, false));
    }
}
