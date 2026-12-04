package io.github.safedecimal.decayingaftermath.client;

import static org.junit.jupiter.api.Assertions.*;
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
    private static final class Graphics extends GuiGraphicsExtractor {
        private List<Draw> draws;
        private Graphics(){super(null,null,0,0);}
        static Graphics create()throws Exception {
            var field=Unsafe.class.getDeclaredField("theUnsafe");field.setAccessible(true);
            var graphics=(Graphics)((Unsafe)field.get(null)).allocateInstance(Graphics.class);
            var pose=GuiGraphicsExtractor.class.getDeclaredField("pose");pose.setAccessible(true);
            pose.set(graphics,new Matrix3x2fStack(32));graphics.draws=new ArrayList<>();return graphics;
        }
        @Override public void skin(Model.Simple model,Identifier texture,float scale,float rx,float ry,float pivot,
                                   int x0,int y0,int x1,int y1) {
            draws.add(new Draw(model,texture,x0,y0,x1,y1));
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
}
