package io.github.safedecimal.decayingaftermath.client;

import com.mojang.blaze3d.vertex.PoseStack;
import io.github.safedecimal.decayingaftermath.anatomy.Segment;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import net.minecraft.SharedConstants;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.core.Direction;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import static io.github.safedecimal.decayingaftermath.medical.BodyPart.*;
import static org.junit.jupiter.api.Assertions.*;

class RagPackMeshTest {
    @BeforeAll static void setup() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    private static ModelPart.Cube cube(float x,float y,float z,float w,float h,float d) {
        return new ModelPart.Cube(0,0,x,y,z,w,h,d,0,0,0,false,64,64,EnumSet.allOf(Direction.class));
    }
    private static ModelPart node(float x,float y,float z,List<ModelPart.Cube> boxes,Map<String,ModelPart> children) {
        var node=new ModelPart(boxes,children);
        node.setInitialPose(PartPose.offset(x,y,z));
        node.resetPose();
        return node;
    }
    private static ModelPart root(Map<String,ModelPart> children) {
        return node(0,0,0,List.of(),children);
    }
    private static List<Segment> pose() {
        return List.of(new Segment("/body",TORSO,-1,Vec3.ZERO,new Vec3(.25,.375,.1875),new Quaternionf()),
                new Segment("/head",HEAD,0,Vec3.Y_AXIS,new Vec3(.25,.3125,.25),new Quaternionf()),
                new Segment("/left_leg",LEFT_LEG,0,new Vec3(.125,-.75,0),new Vec3(.125,.375,.125),new Quaternionf()),
                new Segment("/right_leg",RIGHT_LEG,0,new Vec3(-.125,-.75,0),new Vec3(.125,.375,.125),new Quaternionf()));
    }
    private static ModelPart reference() {
        return root(Map.of(
                "body",node(0,0,0,List.of(cube(-4,0,-3,8,12,6)),Map.of()),
                "head",node(0,0,0,List.of(cube(-4,-10,-4,8,10,8)),Map.of()),
                "left_leg",node(2,12,0,List.of(cube(-2,0,-2,4,12,4)),Map.of()),
                "right_leg",node(-2,12,0,List.of(cube(-2,0,-2,4,12,4)),Map.of())));
    }
    private static RagMobMesh.Group group(RagMobMesh.Mesh mesh,int index) {
        return mesh.groups().stream().filter(g->g.index==index).findFirst().orElseThrow();
    }
    private static boolean contains(RagMobMesh.Group group,ModelPart.Cube box) {
        for (var piece:group.pieces) {
            boolean[] found={false};
            piece.model().root().visit(new PoseStack(),(frame,path,i,cube)->found[0]|=cube==box);
            if (found[0]) return true;
        }
        return false;
    }

    @Test void relocatedHeadEyesAndOffsetFeetBindInTheOriginalFrame() {
        var skull=cube(-4,-10,-4,8,10,8);
        var eye=cube(0,0,0,2,1,0);
        var face=node(0,-2,0,List.of(skull),Map.of("eye",node(1,-5,-4,List.of(eye),Map.of())));
        var foot=cube(-2,0,-2,4,12,4);
        var pack=root(Map.of(
                "body",root(Map.of("nose",node(0,2,0,List.of(),Map.of("replacement",face)))),
                "left_leg",node(0,24,0,List.of(),Map.of("leg2",node(2,-12,0,List.of(foot),Map.of())))));
        // Prior occupants of this shared renderer may have looked around or blinked.
        face.xRot=1.2f;
        face.x=30;
        var mesh=RagPackMesh.bind(pack,reference(),pose());
        var head=group(mesh,1);
        assertTrue(contains(head,skull));
        assertTrue(contains(head,eye));
        assertFalse(contains(group(mesh,0),skull));
        assertTrue(contains(group(mesh,2),foot));
        assertFalse(contains(group(mesh,3),foot));
        assertEquals(8./16,head.max.x-head.min.x,1e-6);
        assertEquals(2,head.pieces.size());
        assertEquals(30,face.x);
        assertEquals(1.2f,face.xRot);
    }

    @Test void replacementDoesNotReviveMissingLimbsOrMoveThemOntoTheWrongFragment() {
        var left=cube(-2,0,-2,4,12,4);
        var right=cube(-2,0,-2,4,12,4);
        var pack=root(Map.of("rig",root(Map.of("a",node(2,12,0,List.of(left),Map.of()),
                "b",node(-2,12,0,List.of(right),Map.of())))));
        var intact=pose();
        var trimmed=RagPackMesh.bind(pack,reference(),List.of(intact.get(0),intact.get(1),intact.get(3)));
        assertFalse(trimmed.groups().stream().anyMatch(g->contains(g,left)));
        assertTrue(contains(group(trimmed,2),right));
        var leg=RagPackMesh.bind(pack,reference(),List.of(intact.get(2).reparent(-1)));
        assertEquals(1,leg.groups().size());
        assertTrue(contains(group(leg,0),left));
        assertFalse(contains(group(leg,0),right));
        var partial=RagPackMesh.bind(pack,reference(),List.of(intact.get(2).crop(7,16).reparent(-1)));
        assertFalse(contains(group(partial,0),left));
        assertEquals(9./16*12/16,group(partial,0).max.y-group(partial,0).min.y,1e-6);
    }

    @Test void emptyPackAndPlainMinecraftUseVanillaGeometry() {
        var vanilla=reference();
        assertNull(RagPackMesh.source(vanilla).vanilla());
        assertEquals(4,RagPackMesh.bind(root(Map.of()),vanilla,pose()).groups().size());
        assertSame(RagMobMesh.mesh(vanilla,pose()),RagMobMesh.mesh(vanilla,pose()));
    }
}
