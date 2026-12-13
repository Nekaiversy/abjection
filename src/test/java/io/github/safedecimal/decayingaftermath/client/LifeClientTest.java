package io.github.safedecimal.decayingaftermath.client;

import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;

class LifeClientTest {
    @Test void lastLifeNoticeLeavesSpectatorViewClearAfterAnimationAndOnReconnect() {
        assertFalse(LifeClient.finishedSpectatorNotice(false,3,3.4));
        assertFalse(LifeClient.finishedSpectatorNotice(false,3,7.49));
        assertTrue(LifeClient.finishedSpectatorNotice(false,3,7.5));
        assertTrue(LifeClient.finishedSpectatorNotice(false,0,0));
        assertFalse(LifeClient.finishedSpectatorNotice(true,3,8));
    }
}
