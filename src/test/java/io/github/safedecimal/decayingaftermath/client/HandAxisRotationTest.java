package io.github.safedecimal.decayingaftermath.client;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class HandAxisRotationTest {
    @Test void shiftWheelTwistsInPlaceWithoutCapturingOrMovingThePointer() {
        var rotation=new HandAxisRotation();
        assertFalse(rotation.scroll(2,false));
        assertTrue(rotation.scroll(3,true));
        assertEquals(15,rotation.degrees(),1e-5);
        assertFalse(rotation.active());
        rotation.cancel();
        assertEquals(15,rotation.degrees(),1e-5,"closing a screen retains calibration");
        rotation.scroll(-3,true);
        assertEquals(0,rotation.angle(),1e-6);
    }

    @Test void wheelSupportsFractionalInputAndWrapsAfterOneFullTurn() {
        var rotation=new HandAxisRotation();
        rotation.scroll(.2,true);
        assertEquals(1,rotation.degrees(),1e-5);
        assertFalse(rotation.scroll(Double.NaN,true));
        assertFalse(rotation.scroll(Double.POSITIVE_INFINITY,true));
        rotation.scroll(72,true);
        assertEquals(1,rotation.degrees(),1e-5);
        rotation.scroll(-.2,true);
        assertEquals(0,rotation.degrees(),1e-5);
    }

    @Test void onlyShiftAndPressedMiddleButtonStartTheGesture() {
        var rotation = new HandAxisRotation();
        assertFalse(rotation.begin(1,true,30,40,30,40));
        assertFalse(rotation.begin(3,true,30,40,30,40));
        assertFalse(rotation.begin(2,false,30,40,30,40));
        assertFalse(rotation.drag(100,100,true));
        assertEquals(0,rotation.angle());
        assertTrue(rotation.begin(2,true,30,40,30,40));
        assertEquals(0,rotation.angle(),"pressing alone does not twist the wrist");
    }

    @Test void horizontalDragTwistsTheArmWhileItsGripStaysFixed() {
        var rotation = new HandAxisRotation();
        rotation.begin(2,true,30,40,30,40);
        rotation.drag(120,160,true);
        assertEquals(Math.PI/2,rotation.angle(),1e-6);
        assertEquals(30,rotation.anchorX());
        assertEquals(40,rotation.anchorY());
        rotation.drag(30,500,true);
        assertEquals(0,rotation.angle(),1e-6,"dragging back reverses the twist regardless of vertical motion");
        assertTrue(rotation.release(2));
        assertFalse(rotation.active());
        assertFalse(rotation.drag(300,300,true));
        assertEquals(0,rotation.angle(),1e-6);
    }

    @Test void shiftReleaseAndNonFiniteInputDoNotRotateOrJumpOnResume() {
        var rotation = new HandAxisRotation();
        rotation.begin(2,true,0,0,5,6);
        rotation.drag(90,0,true);
        float angle=rotation.angle();
        rotation.drag(180,0,false);
        assertEquals(angle,rotation.angle());
        rotation.drag(Double.NaN,0,true);
        rotation.drag(180,0,true);
        assertEquals(angle,rotation.angle());
        assertFalse(rotation.release(1),"releasing a held tool must not end the middle-button gesture");
        rotation.cancel();
        assertFalse(rotation.active());
        assertEquals(angle,rotation.angle(),"the wrist orientation persists after the gesture");
    }

    @Test void turnIsReversibleAndClosesAfterAFullTwist() {
        var rotation = new HandAxisRotation();
        rotation.begin(2,true,0,0,0,0);
        rotation.drag(360,0,true);
        assertEquals(0,rotation.angle(),1e-6);
        rotation.drag(270,0,true);
        assertEquals(-Math.PI/2,rotation.angle(),1e-6);
    }
}
