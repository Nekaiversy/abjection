package io.github.safedecimal.decayingaftermath.ragdola;

import com.mojang.blaze3d.vertex.PoseStack;
import io.github.safedecimal.decayingaftermath.anatomy.ModelRig;
import io.github.safedecimal.decayingaftermath.anatomy.Segment;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.SharedConstants;
import net.minecraft.client.model.geom.LayerDefinitions;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class VillagerFallTest {
    private static Map<ModelLayerLocation,LayerDefinition> layers;

    @BeforeAll static void setup() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        layers=LayerDefinitions.createRoots();
    }

    private static List<Segment> rig(ModelLayerLocation layer,float yaw) {
        var stack=new PoseStack();
        stack.mulPose(new Matrix4f().rotationY(yaw).translate(0,1.501f,0).scale(1,-1,-1));
        var boxes=new ArrayList<ModelRig.Box>();
        layers.get(layer).bakeRoot().visit(stack,(frame,path,index,c)->boxes.add(new ModelRig.Box(
                path,index,new Matrix4f(frame.pose()),new Vec3(c.minX,c.minY,c.minZ).scale(1./16),
                new Vec3(c.maxX,c.maxY,c.maxZ).scale(1./16))));
        return ModelRig.segments(Vec3.ZERO,boxes);
    }

    @Test void foldedArmsAndClothesCannotBalanceACorpseOnItsFeet() {
        var terrain=new RagTerrain();
        terrain.addBox(new AABB(-10,-1,-10,10,0,10));
        for (var layer:List.of(ModelLayers.VILLAGER,ModelLayers.VILLAGER_BABY,ModelLayers.WANDERING_TRADER,ModelLayers.WITCH)) {
            for (boolean reduced:new boolean[]{false,true}) {
                var initial=rig(layer,reduced?.79f:0);
                var torso=initial.getFirst();
                assertEquals("/body",torso.name());
                var owners=RagAttachments.owners(initial);
                for (int i=1;i<initial.size();i++)
                    if(initial.get(i).name().startsWith("/arms")) assertEquals(0,owners[i],layer.toString());
                var motion=new RagPhysics(initial,reduced?new Vec3(.06,.01,.05):Vec3.ZERO);
                motion.collapseMob(reduced?new Vec3(-3,1,-1):null,1);
                for (int tick=0;tick<80;tick++) {
                    motion.solve(terrain,null,List.of(),reduced);
                    var root=motion.segments().getFirst();
                    assertTrue(Double.isFinite(root.center().lengthSqr()));
                    if (tick<48) continue;
                    assertTrue(root.center().y<torso.center().y*.8,
                            layer+" upright at "+tick+" position="+root.center()+" reduced="+reduced);
                    assertTrue(root.rotate(Vec3.Y_AXIS).y<.65,
                            layer+" braced on legs at "+tick+" reduced="+reduced);
                    for (int i=1;i<initial.size();i++) {
                        var sleeve=initial.get(i);
                        if (!sleeve.name().startsWith("/arms")) continue;
                        var current=motion.segments().get(i);
                        Vec3 axis=current.rotate(Vec3.X_AXIS);
                        Vec3 rest=torso.unrotate(sleeve.rotate(Vec3.X_AXIS));
                        assertTrue(root.unrotate(axis).dot(rest)>.999,
                                layer+" folded sleeves twisted away from chest at "+tick);
                        Vec3 chest=root.toLocal(current.center());
                        Vec3 start=torso.toLocal(sleeve.center());
                        assertTrue(chest.distanceTo(start)<.001,
                                layer+" "+sleeve.name()+" rose toward the face at "+tick+": "+start+" -> "+chest);
                    }
                }
            }
        }
    }

    @Test void coatHatAndNoseShareTheActualBodyWhileLegsStayArticulated() {
        var pose=rig(ModelLayers.VILLAGER,.41f);
        var owners=RagAttachments.owners(pose);
        var names=pose.stream().map(Segment::name).toList();
        assertEquals(0,owners[names.indexOf("/body/jacket")]);
        for (String child:List.of("/head/nose","/head/hat","/head/hat/hat_rim"))
            assertEquals(names.indexOf("/head"),owners[names.indexOf(child)],child);
        for (String leg:List.of("/left_leg","/right_leg"))
            assertEquals(names.indexOf(leg),owners[names.indexOf(leg)]);
    }

    @Test void foldedArmRollWaitsForContact() {
        var rig=rig(ModelLayers.VILLAGER,.2f);
        var free=new RagPhysics(rig,Vec3.ZERO);
        var falling=new RagPhysics(rig,Vec3.ZERO);
        var air=new RagTerrain();
        falling.collapseMob(new Vec3(1,1,1),1);
        for (int i=0;i<10;i++) {
            free.solve(air,null,List.of(),false);
            falling.solve(air,null,List.of(),false);
        }
        assertEquals(free.segments(),falling.segments());
    }
}
