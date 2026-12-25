package io.github.safedecimal.decayingaftermath.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.*;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;

/** The same straps, buckles, canvas shell and pockets as the loose item model. */
public final class Backpack3dRenderer extends RenderLayer<AvatarRenderState, PlayerModel> {
    static final Identifier ATLAS = Identifier.fromNamespaceAndPath("abjection", "textures/item/backpack.png");
    public static final RenderStateDataKey<Boolean> WORN = RenderStateDataKey.create();
    private final ModelPart pack;

    public Backpack3dRenderer(RenderLayerParent<AvatarRenderState, PlayerModel> parent) {
        super(parent);
        var mesh = new MeshDefinition();
        var boxes = CubeListBuilder.create();
        boxes.texOffs(0,0).addBox(-4f,1f,2.5f,8f,10f,4f);
        boxes.texOffs(64,0).addBox(-4f,0f,3f,8f,3f,4f);
        boxes.texOffs(32,0).addBox(-4f,3f,6.5f,8f,1f,1f);
        boxes.texOffs(32,32).addBox(-3f,6f,6f,6f,4f,2f);
        boxes.texOffs(64,0).addBox(-3f,6f,8f,6f,1f,0.5f);
        boxes.texOffs(96,0).addBox(-1f,6.5f,8.5f,2f,1f,0.5f);
        boxes.texOffs(32,0).addBox(-4f,10f,3f,8f,1f,4f);
        boxes.texOffs(32,0).addBox(-1.5f,-1f,4f,3f,1f,1f);
        boxes.texOffs(32,0).addBox(-3.0f,0f,7f,1f,5f,1f);
        boxes.texOffs(96,0).addBox(-3.0f,3f,8f,1f,1f,1f);
        boxes.texOffs(0,0).addBox(-5.25f,5f,3f,1.5f,5f,3f);
        boxes.texOffs(64,0).addBox(-5.25f,5f,3f,1.5f,1f,3f);
        boxes.texOffs(32,0).addBox(-3.5f,-0.5f,-2.6f,1f,1f,6f);
        boxes.texOffs(32,0).addBox(-3.5f,0f,-2.65f,1f,10f,1f);
        boxes.texOffs(96,0).addBox(-3.5f,6f,-2.9f,1f,1f,1f);
        boxes.texOffs(32,0).addBox(2.0f,0f,7f,1f,5f,1f);
        boxes.texOffs(96,0).addBox(2.0f,3f,8f,1f,1f,1f);
        boxes.texOffs(0,0).addBox(3.75f,5f,3f,1.5f,5f,3f);
        boxes.texOffs(64,0).addBox(3.75f,5f,3f,1.5f,1f,3f);
        boxes.texOffs(32,0).addBox(2.5f,-0.5f,-2.6f,1f,1f,6f);
        boxes.texOffs(32,0).addBox(2.5f,0f,-2.65f,1f,10f,1f);
        boxes.texOffs(96,0).addBox(2.5f,6f,-2.9f,1f,1f,1f);
        mesh.getRoot().addOrReplaceChild("pack", boxes, PartPose.ZERO);
        pack = LayerDefinition.create(mesh, 128, 128).bakeRoot();
    }

    @Override public void submit(PoseStack pose, SubmitNodeCollector collector, int light,
            AvatarRenderState state, float yaw, float pitch) {
        if (state.isInvisible || !Boolean.TRUE.equals(state.getData(WORN))) return;
        pose.pushPose();
        getParentModel().body.translateAndRotate(pose);
        collector.submitModelPart(pack, pose, RenderTypes.entityCutout(ATLAS), light, OverlayTexture.NO_OVERLAY, null);
        pose.popPose();
    }
}
