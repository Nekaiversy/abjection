package io.github.safedecimal.decayingaftermath.client;

import com.mojang.blaze3d.vertex.PoseStack;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class HandAxialGeometryTest {
    @Test void twistingChangesTheArmFacesWithoutMovingItsLongAxisOrScreenPose() {
        for(boolean slim:new boolean[]{false,true})for(boolean left:new boolean[]{false,true}) {
            float screenAngle=1.1f;
            var straight=Minigame3dRenderer.handGeometry(slim,left,screenAngle,0);
            var twisted=Minigame3dRenderer.handGeometry(slim,left,screenAngle,(float)Math.PI/2);
            var straightPose=straight.getChild("hand_pose");
            var twistedPose=twisted.getChild("hand_pose");
            assertEquals(screenAngle,twistedPose.zRot);
            assertEquals((float)Math.PI/2,twistedPose.getChild("limb").yRot);
            for(float end:new float[]{-6,0,6}) {
                assertVectorEquals(point(straightPose,0,end,0),point(twistedPose,0,end,0));
            }
            assertTrue(point(straightPose,2,0,0).distance(point(twistedPose,2,0,0))>2,
                    "off-axis skin vertices must actually turn in 3D");
        }
    }

    @Test void flatProjectionShowsBackAndSideSkinAfterAxialTurns() {
        var front=CuMedicalHand.axialFaces(0);
        var back=CuMedicalHand.axialFaces((float)Math.PI);
        var side=CuMedicalHand.axialFaces((float)Math.PI/2);
        assertEquals(36,front.frontWidth());
        assertEquals(9,front.sideWidth());
        assertEquals(front.frontWidth(),back.frontWidth());
        assertEquals(front.sideWidth(),back.sideWidth());
        assertEquals(44,front.frontU());
        assertEquals(52,back.frontU());
        assertEquals(front.frontWidth(),side.sideWidth());
        assertEquals(front.sideWidth(),side.frontWidth());
    }

    private static Vector3f point(net.minecraft.client.model.geom.ModelPart pose,float x,float y,float z) {
        var stack=new PoseStack();
        pose.translateAndRotate(stack);
        pose.getChild("limb").translateAndRotate(stack);
        return stack.last().pose().transformPosition(x,y,z,new Vector3f());
    }

    private static void assertVectorEquals(Vector3f expected,Vector3f actual) {
        assertEquals(expected.x,actual.x,1e-6);
        assertEquals(expected.y,actual.y,1e-6);
        assertEquals(expected.z,actual.z,1e-6);
    }
}
