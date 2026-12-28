package io.github.safedecimal.decayingaftermath.medical;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class BackpackPolicyTest {
    @Test void backpackHasTheVanillaMainInventoryCapacity() {
        assertEquals(27, BackpackPolicy.SLOT_COUNT);
    }

    @Test void tearRequiresHeavyLoadAndTinyRandomRoll() {
        assertFalse(BackpackPolicy.overloaded(119, 80));
        assertTrue(BackpackPolicy.overloaded(120, 80));
        assertTrue(BackpackPolicy.shouldTear(120, 80, 0f));
        assertFalse(BackpackPolicy.shouldTear(120, 80, .01f));
        assertFalse(BackpackPolicy.shouldTear(60, 80, 0f));
    }
}
