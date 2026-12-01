package io.github.safedecimal.decayingaftermath.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import io.github.safedecimal.decayingaftermath.medical.BodyPart;
import io.github.safedecimal.decayingaftermath.medical.SeveredLimb;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.world.entity.player.PlayerModelType;
import net.minecraft.world.entity.player.PlayerSkin;

final class SeveredLimbRenderer extends EntityRenderer<SeveredLimb, SeveredLimbRenderer.State> {
    private final ModelPart wide;
    private final ModelPart slim;

    SeveredLimbRenderer(EntityRendererProvider.Context context) {
        super(context);
        wide = context.bakeLayer(ModelLayers.PLAYER);
        slim = context.bakeLayer(ModelLayers.PLAYER_SLIM);
    }

    @Override public State createRenderState() { return new State(); }

    @Override public void extractRenderState(SeveredLimb entity, State state, float partialTick) {
        super.extractRenderState(entity, state, partialTick);
        var connection = Minecraft.getInstance().getConnection();
        var owner = connection == null ? null : connection.getPlayerInfo(entity.owner());
        state.skin = owner == null ? DefaultPlayerSkin.getDefaultSkin() : owner.getSkin();
        state.part = entity.part();
        state.yaw = entity.getYRot();
    }

    @Override public void submit(State state, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
        var root = state.skin.model() == PlayerModelType.SLIM ? slim : wide;
        boolean left = state.part == BodyPart.LEFT_ARM || state.part == BodyPart.LEFT_LEG;
        String side = left ? "left_" : "right_";
        var limb = root.getChild(side + (state.part.isLeg() ? "leg" : "arm"));
        limb.setPos(0, 0, 0);
        var layer = RenderTypes.entityCutout(state.skin.body().texturePath());
        pose.pushPose();
        pose.translate(0, .151, 0);
        pose.rotateDegrees(Axis.YP,state.yaw);
        pose.translate(state.part.isLeg() ? 0 : (left ? -.0625 : .0625), 0, state.part.isLeg() ? -.375 : -.25);
        pose.rotateDegrees(Axis.XP,90);
        collector.submitModelPart(limb, pose, layer, state.lightCoords, OverlayTexture.NO_OVERLAY, null);
        pose.popPose();
    }

    static final class State extends EntityRenderState {
        PlayerSkin skin;
        BodyPart part;
        float yaw;
    }
}
