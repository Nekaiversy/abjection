package io.github.safedecimal.decayingaftermath.client;

import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import io.github.safedecimal.decayingaftermath.client.mixin.GuiPointerAccessor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.pip.PictureInPictureRenderer;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.*;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.gui.pip.PictureInPictureRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.joml.Vector2f;
import java.util.ArrayList;
import java.util.List;

/** One depth buffer per group. Capture only extracted render states, never live slots or entities. */
public final class InventoryScene extends PictureInPictureRenderer<InventoryScene.Frame> {
    interface Draw { void submit(PoseStack pose, SubmitNodeCollector collector); }
    public record Frame(int x0,int y0,int x1,int y1,float scale,List<Draw> draws) implements PictureInPictureRenderState {
        @Override public ScreenRectangle scissorArea() { return null; }
        @Override public ScreenRectangle bounds() { return new ScreenRectangle(x0,y0,x1-x0,y1-y0); }
    }
    @Override public Class<Frame> getRenderStateClass() { return Frame.class; }
    @Override protected String getTextureLabel() { return "Abjection inventory"; }
    @Override protected float getTranslateY(int height,int guiScale) { return 0; }
    @Override protected void renderToTexture(Frame frame,PoseStack pose,SubmitNodeCollector collector) {
        Minecraft.getInstance().gameRenderer.lighting().setupFor(Lighting.Entry.ENTITY_IN_UI);
        pose.translate((frame.x0-frame.x1)*.5f/frame.scale,0,0);
        for (Draw draw : frame.draws) {
            pose.pushPose();
            draw.submit(pose,collector);
            pose.popPose();
        }
    }

    static ModelPart bake(CubeListBuilder boxes) {
        MeshDefinition mesh=new MeshDefinition();
        mesh.getRoot().addOrReplaceChild("object",boxes,PartPose.ZERO);
        return LayerDefinition.create(mesh,128,128).bakeRoot();
    }

    static final class Group {
        final List<Draw> draws = new ArrayList<>();
        void model(ModelPart mesh, Identifier texture, double x, double y, float z, float size, float pitch, float yaw, float roll) {
            draws.add((pose,collector)->{
                pose.translate((float)x,(float)y,z);
                pose.rotateDegrees(Axis.ZP,roll);
                pose.rotateDegrees(Axis.XP,pitch);
                pose.rotateDegrees(Axis.YP,yaw);
                pose.scale(size,size,size);
                collector.submitModelPart(mesh,pose,RenderTypes.entityCutout(texture),15728880,OverlayTexture.NO_OVERLAY,null);
            });
        }
        void item(ItemStack stack,double x,double y,float size,float pitch,float yaw,float roll) {
            if(stack.isEmpty())return;
            var client=Minecraft.getInstance();
            var state=new ItemStackRenderState();
            client.getItemModelResolver().updateForTopItem(state,stack,ItemDisplayContext.GROUND,client.level,client.player,0);
            var box=state.getModelBoundingBox();
            var center=box.getCenter();
            float scale=(float)(size/Math.max(.1,Math.max(box.getXsize(),box.getYsize())));
            draws.add((pose,collector)->{
                pose.translate((float)x,(float)y,-size*.6f);
                pose.rotateDegrees(Axis.ZP,roll);
                pose.rotateDegrees(Axis.XP,pitch);
                pose.rotateDegrees(Axis.YP,yaw);
                pose.scale(scale,-scale,-scale);
                pose.translate(-center.x(),-center.y(),-center.z());
                state.submit(pose,collector,15728880,OverlayTexture.NO_OVERLAY,0);
            });
        }
        void render(GuiGraphicsExtractor g,float x,float y,float w,float h) {
            Vector2f pos=g.pose().transformPosition(x,y,new Vector2f());
            float s=g.pose().m00();
            int left=Math.round(pos.x),top=Math.round(pos.y);
            var frame=new Frame(left,top,left+Math.max(1,Math.round(w*s)),top+Math.max(1,Math.round(h*s)),s,List.copyOf(draws));
            ((GuiPointerAccessor)(Object)g).abjection$scene().addPicturesInPictureState(frame);
        }
    }
}
