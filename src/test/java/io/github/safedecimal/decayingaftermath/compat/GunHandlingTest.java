package io.github.safedecimal.decayingaftermath.compat;

import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;

class GunHandlingTest {
    @Test void lightPistolsStayResponsiveWhileHeavyGunsTakeTimeToRaise() {
        assertEquals(.16f,GunHandling.aim(.16f,1));
        assertEquals(.32f,GunHandling.draw(.32f,1));
        assertTrue(GunHandling.draw(1.3f,10.5f)>2);
        assertTrue(GunHandling.aim(.35f,10.5f)>1);
        float previous=0;
        for(int i=0;i<=60;i++){
            float aim=GunHandling.aim(.20f,i*.5f);
            assertTrue(aim>=previous && aim<=1.56f);
            previous=aim;
        }
    }
    @Test void invalidPackWeightsAndInstantActionsDoNotLockPlayers() {
        for(float bad:new float[]{Float.NaN,Float.POSITIVE_INFINITY,-1,0})
            assertEquals(.4f,GunHandling.draw(.4f,bad));
        assertEquals(0,GunHandling.aim(0,20));
        assertEquals(0,GunHandling.draw(0,20));
    }
}
