package io.github.safedecimal.decayingaftermath.client;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class HandPositionPoseTest {
    @Test void stoppedPalmHasAStableReachButChangingItsPositionChangesInclination() {
        var left=HandPositionPose.at(32,128,256,256,false);
        var right=HandPositionPose.at(224,128,256,256,false);
        var above=HandPositionPose.at(128,32,256,256,false);
        var below=HandPositionPose.at(128,224,256,256,false);
        assertEquals(left,HandPositionPose.at(32,128,256,256,false));
        assertTrue(left.roll()<right.roll());
        assertTrue(left.yaw()>right.yaw());
        assertTrue(above.pitch()>below.pitch());
        assertTrue(above.roll()>below.roll());
    }

    @Test void mirroredArmsReachFromOppositeOriginsWithTheSameVerticalInclination() {
        var right=HandPositionPose.at(64,100,256,256,false);
        var left=HandPositionPose.at(192,100,256,256,true);
        assertEquals(-right.roll(),left.roll(),1e-6);
        assertEquals(-right.yaw(),left.yaw(),1e-6);
        assertEquals(right.pitch(),left.pitch(),1e-6);
    }

    @Test void guiScaleChangesCoordinatesWithoutChangingTheAnatomicalPose() {
        var small=HandPositionPose.at(32,64,256,256,false);
        var large=HandPositionPose.at(96,192,768,768,false);
        assertEquals(small.roll(),large.roll(),1e-6);
        assertEquals(small.pitch(),large.pitch(),1e-6);
        assertEquals(small.yaw(),large.yaw(),1e-6);
    }

    @Test void screenEdgesAndInvalidInputCannotFlipOrPoisonTheRenderedHand() {
        for(double x:new double[]{0,128,256,Double.NaN}) for(double y:new double[]{0,128,256,Double.NaN}) {
            var pose=HandPositionPose.at(x,y,256,256,false);
            assertTrue(Float.isFinite(pose.roll())&&Float.isFinite(pose.pitch())&&Float.isFinite(pose.yaw()));
            assertTrue(Math.abs(pose.roll())<Math.PI/2);
        }
    }
}
