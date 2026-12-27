package io.github.safedecimal.decayingaftermath.anatomy;

import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;

class GunTraumaTest {
    @Test void directHeavyContactCanSeverButGlancesAndLightPistolsDoNot() {
        var trauma = new LocalTrauma();
        assertFalse(trauma.strike("right",.6,LocalTrauma.gunLoad("glock_17","9mm",6,1,1,false,.6),0));
        assertFalse(trauma.strike("left",.6,LocalTrauma.gunLoad("m107","50bmg",55,.12,1,false,.6),0));
        assertTrue(trauma.strike("right",.6,LocalTrauma.gunLoad("m107","50bmg",55,1,1,false,.6),1));
        assertEquals(0,LocalTrauma.gunLoad("m107","50bmg",0,1,1,false,.6));
        assertEquals(0,LocalTrauma.gunLoad("m107","50bmg",Float.NaN,1,1,false,.6));
    }
    @Test void distalContactAndJointsAreMoreVulnerableAndPelletsStayLocal() {
        assertTrue(LocalTrauma.gunLoad("svd","762x54",14,1,1,true,.84)>13.5);
        assertTrue(LocalTrauma.gunLoad("svd","762x54",14,1,1,false,.25)<13.5);
        var trauma=new LocalTrauma();
        double pellet=LocalTrauma.gunLoad("m870","12g",4,1,1,false,.6);
        for(int i=0;i<5;i++)assertFalse(trauma.strike("left",.6,pellet,1));
        assertFalse(trauma.strike("right",.6,pellet,1));
        assertFalse(trauma.strike("left",.2,pellet,1));
        assertTrue(trauma.strike("left",.6,pellet,1));
    }
}
