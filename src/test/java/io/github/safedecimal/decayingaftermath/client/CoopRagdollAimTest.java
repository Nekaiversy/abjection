package io.github.safedecimal.decayingaftermath.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

class CoopRagdollAimTest {
    @Test void findsTheFirstContactWithTheNativeRagdollPartProxy() {
        double distance = CoopRagdollAim.hitDistance(Vec3.ZERO, new Vec3(0, 0, 4.5), new Vec3(0, 0, 4), .5, 4);

        assertEquals(3.5, distance, 1.0e-6);
    }

    @Test void rejectsPartProxiesOutsideTheViewRayOrReach() {
        assertTrue(Double.isNaN(CoopRagdollAim.hitDistance(Vec3.ZERO, new Vec3(0, 0, 4.5), new Vec3(.5, 0, 4), .5, 4)));
        assertTrue(Double.isNaN(CoopRagdollAim.hitDistance(Vec3.ZERO, new Vec3(0, 0, 4.5), new Vec3(0, 0, 5), .5, 4)));
        assertTrue(Double.isNaN(CoopRagdollAim.hitDistance(Vec3.ZERO, new Vec3(0, 0, 4.5), new Vec3(0, 0, -1), .5, 4)));
        assertTrue(Double.isNaN(CoopRagdollAim.hitDistance(Vec3.ZERO, Vec3.ZERO, Vec3.ZERO, .5, 4)));
    }

    @Test void onlyOcclusionBeforeTheBodyContactBlocksSelection() {
        assertTrue(CoopRagdollAim.blockedBefore(3.5, 2));
        assertFalse(CoopRagdollAim.blockedBefore(3.5, 3.5));
        assertFalse(CoopRagdollAim.blockedBefore(3.5, 4));
    }
}
