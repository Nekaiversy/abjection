package io.github.safedecimal.decayingaftermath.client;

import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;

class LifeClientTest {
    @Test void theLastHeartLeavesRoomForTheSceneAndTheSpirit() {
        assertFalse(LifeClient.showHearts(0,true));
        assertFalse(LifeClient.showHearts(0,false));
        assertFalse(LifeClient.showHearts(3,true));
        assertTrue(LifeClient.showHearts(1,false));
    }
}
