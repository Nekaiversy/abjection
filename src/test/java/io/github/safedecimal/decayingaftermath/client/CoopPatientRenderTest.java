package io.github.safedecimal.decayingaftermath.client;

import static org.junit.jupiter.api.Assertions.*;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import io.github.safedecimal.decayingaftermath.medical.BodyPart;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.model.Model;
import net.minecraft.core.ClientAsset;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.PlayerModelType;
import net.minecraft.world.entity.player.PlayerSkin;
import org.joml.Matrix3x2fStack;
import org.junit.jupiter.api.Test;
import sun.misc.Unsafe;

/** Captures real 3D skin submissions without a window or Minecraft singleton. */
final class CoopPatientRenderTest {
    private record Draw(Model.Simple model,Identifier skin,int x0,int y0,int x1,int y1) {}
    private record SkinFace(Identifier skin,int sourceWidth) {}
    private static final class Graphics extends GuiGraphicsExtractor {
        private List<Draw> draws;
        private List<SkinFace> faces;
        private Graphics(){super(null,null,0,0);}
        static Graphics create()throws Exception {
            var field=Unsafe.class.getDeclaredField("theUnsafe");field.setAccessible(true);
            var graphics=(Graphics)((Unsafe)field.get(null)).allocateInstance(Graphics.class);
            var pose=GuiGraphicsExtractor.class.getDeclaredField("pose");pose.setAccessible(true);
            pose.set(graphics,new Matrix3x2fStack(32));graphics.draws=new ArrayList<>();graphics.faces=new ArrayList<>();return graphics;
        }
        @Override public void skin(Model.Simple model,Identifier texture,float scale,float rx,float ry,float pivot,
                                   int x0,int y0,int x1,int y1) {
            draws.add(new Draw(model,texture,x0,y0,x1,y1));
        }
        @Override public void blit(RenderPipeline pipeline,Identifier texture,int x,int y,float u,float v,
                                   int width,int height,int sourceWidth,int sourceHeight,int textureWidth,int textureHeight,int tint) {
            faces.add(new SkinFace(texture,sourceWidth));
        }
    }
    private static PlayerSkin skin(String name,PlayerModelType model) {
        return new PlayerSkin(new ClientAsset.ResourceTexture(Identifier.fromNamespaceAndPath("abjection","test/"+name)),null,null,model,true);
    }
    @Test void procedureSubmitsExplicitPatientTextureAndTheirArmGeometry()throws Exception {
        var slim=skin("patient_slim",PlayerModelType.SLIM);
        var wide=skin("other_patient",PlayerModelType.WIDE);
        var a=Graphics.create();var b=Graphics.create();
        Minigame3dRenderer.draw3dProcedureLimb(a,BodyPart.LEFT_ARM,128,128,slim);
        Minigame3dRenderer.draw3dProcedureLimb(b,BodyPart.LEFT_ARM,128,128,wide);
        assertEquals(slim.body().texturePath(),a.draws.getFirst().skin());
        assertEquals(wide.body().texturePath(),b.draws.getFirst().skin());
        assertNotSame(a.draws.getFirst().model(),b.draws.getFirst().model());
        assertEquals(1,a.draws.size());assertEquals(1,b.draws.size());
    }
    @Test void defibChestSubmitsPatientAppearanceAtTransformedBounds()throws Exception {
        var patient=skin("defib_patient",PlayerModelType.WIDE);var g=Graphics.create();
        g.pose().translate(20,10);g.pose().scale(.75f,.75f);
        Minigame3dRenderer.draw3dDefibChest(g,128,128,patient);
        assertEquals(1,g.draws.size());var draw=g.draws.getFirst();
        assertEquals(patient.body().texturePath(),draw.skin());
        assertTrue(draw.x0()>20&&draw.y0()>10);assertTrue(draw.x1()>draw.x0()&&draw.y1()>draw.y0());
    }
    @Test void unresolvedRemotePatientNeverFallsBackToTheHelpersSkin()throws Exception {
        var g=Graphics.create();
        Minigame3dRenderer.draw3dProcedureLimb(g,BodyPart.LEFT_ARM,128,128,null);
        Minigame3dRenderer.draw3dDefibChest(g,128,128,null);
        assertTrue(g.draws.isEmpty());
    }
    @Test void anatomicalInventoryUsesExplicitPatientSkinAndTheirNativeArmWidth()throws Exception {
        var patient=skin("inventory_patient",PlayerModelType.SLIM);var g=Graphics.create();
        var torso=MinecraftBodyLayout.box(BodyPart.TORSO,true);
        MinecraftBodyRenderer.part(g,BodyPart.TORSO,torso.x(),torso.y(),torso.width(),torso.height(),0xFFFFFFFF,patient);
        var arm=MinecraftBodyLayout.box(BodyPart.LEFT_ARM,true);
        MinecraftBodyRenderer.part(g,BodyPart.LEFT_ARM,arm.x(),arm.y(),arm.width(),arm.height(),0xFFFFFFFF,patient);
        assertEquals(4,g.faces.size());
        assertTrue(g.faces.stream().allMatch(face->face.skin().equals(patient.body().texturePath())));
        assertEquals(8,g.faces.getFirst().sourceWidth());
        assertEquals(3,g.faces.getLast().sourceWidth());
        var missing=Graphics.create();
        MinecraftBodyRenderer.part(missing,BodyPart.TORSO,94,52,32,48,0xFFFFFFFF,null);
        assertTrue(missing.faces.isEmpty());
    }
}
