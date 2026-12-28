package io.github.safedecimal.decayingaftermath.client;

import io.github.safedecimal.decayingaftermath.anatomy.Segment;
import io.github.safedecimal.decayingaftermath.medical.BodyPart;
import java.util.List;
import net.minecraft.SharedConstants;
import net.minecraft.client.model.geom.LayerDefinitions;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class RagMobMeshTest {
    @Test void clippedSkinUsesOriginalTextureIntervalsWithoutMutatingTheRendererCube() {
        var cube=new net.minecraft.client.model.geom.ModelPart.Cube(16,8,-2,-2,-2,4,12,4,
                0,0,0,true,64,64,java.util.EnumSet.allOf(net.minecraft.core.Direction.class));
        var top=RagMobMesh.crop(cube,new Segment.Slice(0,6));
        var bottom=RagMobMesh.crop(cube,new Segment.Slice(6,16));
        for (int i=0;i<cube.polygons.length;i++) {
            var original=cube.polygons[i];
            if (Math.abs(original.normal().y())>.5) continue;
            for (int j=0;j<original.vertices().length;j++) {
                var v=original.vertices()[j];
                var upper=top.polygons[i].vertices()[j];
                var lower=bottom.polygons[i].vertices()[j];
                assertEquals(v.u(),upper.u(),1e-6);
                assertEquals(v.u(),lower.u(),1e-6);
                if (v.y()==-2) {
                    assertEquals(v,upper);
                    assertEquals(2.5,lower.y(),1e-6);
                    assertNotEquals(v.v(),lower.v());
                } else {
                    assertEquals(10,v.y(),1e-6);
                    assertEquals(v,lower);
                    assertEquals(2.5,upper.y(),1e-6);
                    assertNotEquals(v.v(),upper.v());
                }
            }
        }
    }

    @Test void ribsAndBothTendrilLayersKeepTheirPivotsWithoutChangingSolidBounds() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        var layers = LayerDefinitions.createRoots();
        var pose = List.of(new Segment("/bone/body",BodyPart.TORSO,-1,Vec3.ZERO,new Vec3(.5,.6,.3),new Quaternionf()),
                new Segment("/bone/body/head",BodyPart.HEAD,0,Vec3.ZERO,new Vec3(.5,.5,.3),new Quaternionf()));
        var base = RagMobMesh.bind(layers.get(ModelLayers.WARDEN).bakeRoot(),pose);
        var body = base.groups().stream().filter(g -> g.index==0).findFirst().orElseThrow();
        var head = base.groups().stream().filter(g -> g.index==1).findFirst().orElseThrow();
        assertEquals(3,body.pieces.size());
        assertEquals(3,head.pieces.size());
        assertEquals(18f/16,body.max.x-body.min.x,1e-6);
        assertEquals(11f/16,body.max.z-body.min.z,1e-6);
        assertEquals(16f/16,head.max.x-head.min.x,1e-6);
        assertEquals(2,body.pieces.stream().filter(p -> Math.abs(p.bind().m30())==7f/16 && p.bind().m32()==-4f/16).count());
        var glow = RagMobMesh.bind(layers.get(ModelLayers.WARDEN_TENDRILS).bakeRoot(),pose);
        assertEquals(1,glow.groups().size());
        var ears = glow.groups().getFirst();
        assertEquals(1,ears.index);
        assertEquals(2,ears.pieces.size());
        for (float x : new float[]{-.5f,.5f}) {
            var pivot = ears.pieces.stream().filter(p -> p.bind().m30()==x).findFirst().orElseThrow().bind();
            assertEquals(-12f/16,pivot.m31());
            assertTrue(head.pieces.stream().anyMatch(p -> p.bind().equals(pivot)));
        }
    }
}
