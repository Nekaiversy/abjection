package io.github.safedecimal.decayingaftermath.client;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class BandageWrapMotionTest {
    private static double advance(BandageWrapMotion wrap,double degrees) {
        double r=Math.toRadians(degrees);return wrap.advance(128+Math.sin(r)*96,128-Math.cos(r)*96);
    }
    @Test void fullCoverageDoesNotStopFurtherWraps() {
        var wrap=new BandageWrapMotion();wrap.grab(128,32);double turns=0;for(int i=1;i<=144;i++)turns+=advance(wrap,i*5);
        assertEquals(2,turns,.000001);assertEquals(1,wrap.coverage());assertTrue(wrap.angle()>700);
    }
    @Test void backtrackingCannotFarmCareOrRefill() {
        var wrap=new BandageWrapMotion();wrap.grab(128,32);advance(wrap,20);advance(wrap,40);assertEquals(0,advance(wrap,20));assertEquals(0,advance(wrap,40));
    }
    @Test void teleportingAcrossTheRingEarnsNothing() {
        var wrap=new BandageWrapMotion();wrap.grab(128,32);assertEquals(0,advance(wrap,180));assertEquals(0,wrap.angle());
    }
    @Test void paymentsUseSourceTwentyDegreeSteps() {
        var wrap=new BandageWrapMotion();wrap.grab(128,32);assertEquals(0,advance(wrap,10));assertEquals(1.0/18,advance(wrap,20),.000001);
    }

    private static double drag(BandageWrapMotion wrap,double degrees) {
        double angle=Math.toRadians(degrees);
        return wrap.dragRoll(128+Math.sin(angle)*90,128-Math.cos(angle)*90);
    }
    @Test void onlyAPressedRollCanWrapAndDuplicateSamplesDoNotAdvance() {
        var wrap=new BandageWrapMotion();
        for(int i=1;i<=18;i++)assertEquals(0,drag(wrap,20*i));
        wrap.grabRoll(128,31);
        double turns=0;
        for(int i=1;i<=12;i++){
            turns+=drag(wrap,30*i);
            assertEquals(0,drag(wrap,30*i));
        }
        assertEquals(1,turns,1e-6);
        assertEquals(1,wrap.turns());
        wrap.releaseRoll();
        for(int i=1;i<=18;i++)assertEquals(0,drag(wrap,20*i));
        assertEquals(360,wrap.angle(),1e-6);
    }
    @Test void shortcutsAndRepeatedGrabsCannotWindTheDressing() {
        var wrap=new BandageWrapMotion();
        wrap.grabRoll(128,31);
        assertEquals(0,wrap.dragRoll(128,128));
        assertEquals(0,drag(wrap,60));
        assertEquals(0,drag(wrap,240));
        wrap.releaseRoll();
        wrap.grabRoll(128,218);
        assertEquals(0,drag(wrap,180));
        assertEquals(0,wrap.angle());
        drag(wrap,220);drag(wrap,180);
        assertEquals(0,drag(wrap,220));
    }
    @Test void heldRollStaysOutsideTheLimbAndInsideTheWorkArea() {
        var wrap=new BandageWrapMotion();
        wrap.grabRoll(128,31);
        wrap.dragRoll(128,100);
        assertEquals(62,wrap.rollY(),1e-6);
        wrap.dragRoll(350,128);
        assertEquals(230,wrap.rollX(),1e-6);
    }

    @Test void laidStripsTrackMaterialAndCannotDisappearWhenRetracingAnArc() {
        var wrap=new BandageWrapMotion();
        wrap.grabRoll(128,31);
        drag(wrap,12);
        assertEquals(0,wrap.coverage());
        drag(wrap,60);
        drag(wrap,120);
        assertEquals(1f/3,wrap.coverage(),1e-6);
        drag(wrap,60);
        drag(wrap,0);
        assertEquals(1f/3,wrap.coverage(),1e-6);
        assertEquals(0,drag(wrap,60));
        assertEquals(0,drag(wrap,120));
    }
}
