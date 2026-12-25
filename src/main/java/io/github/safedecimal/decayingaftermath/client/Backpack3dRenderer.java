package io.github.safedecimal.decayingaftermath.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;

/** Leather field pack, fitted to the torso independently of the chest equipment slot. */
public final class Backpack3dRenderer extends RenderLayer<AvatarRenderState, PlayerModel> {
    // Stones and medical instruments keep their original 128px material swatches.
    static final Identifier ATLAS = Identifier.fromNamespaceAndPath("abjection", "textures/entity/field_materials.png");
    private static final Identifier CANVAS = Identifier.fromNamespaceAndPath("abjection", "textures/item/backpack.png");
    public static final RenderStateDataKey<Boolean> WORN = RenderStateDataKey.create();
    public static final RenderStateDataKey<Boolean> HIGHLIGHT = RenderStateDataKey.create();
    private static final ModelPart PACK = bake(false);
    private static final ModelPart OVER_ARMOR = bake(true);

    public Backpack3dRenderer(RenderLayerParent<AvatarRenderState, PlayerModel> parent) {
        super(parent);
    }

    // A texel is one unit on the player skin. The tiny inflations separate adjacent
    // faces while leaving the model on the same pixel grid as the torso.
    static ModelPart bake(boolean armored) {
        int gap = armored ? 1 : 0;
        var boxes = CubeListBuilder.create();
        // Satchel, overlapping flap, blanket roll and three exterior pockets.
        boxes.texOffs(0, 0).addBox(-4, .625f, 1.75f + gap, 8, 11, 4, new CubeDeformation(-.0625f))
                .texOffs(26, 0).addBox(-4, 2.5625f, 2 + gap, 8, 3, 5, new CubeDeformation(.125f))
                .texOffs(26, 10).addBox(-5, .375f, 5.125f + gap, 10, 2, 3)
                .texOffs(0, 16).addBox(-3, 6.625f, 5.625f + gap, 6, 4, 2)
                .texOffs(17, 16).addBox(-5, 5.5f, 2.5f + gap, 2, 5, 3)
                .texOffs(17, 16).addBox(3, 5.5f, 2.5f + gap, 2, 5, 3);

        // Extra texels for the longer straps over armor keep the leather pattern to scale.
        var hem = new CubeDeformation(.0625f);
        // The inner edges of both the wide R15 arm and the armored shoulder sit at x = ±3.
        for (float x : new float[]{-2.875f, 1.875f}) {
            boxes.texOffs(armored ? 28 : 0, armored ? 16 : 25)
                    .addBox(x, -.25f - gap, -2.75f - gap, 1, 1 + gap, 6 + 2 * gap, hem)
                    .texOffs(54, 0).addBox(x, .125f, -2.75f - gap, 1, 10, 1)
                    .texOffs(armored ? 46 : 16, armored ? 16 : 25)
                    .addBox(x, 9.125f, -2.75f - gap, 1, 1, 6 + 2 * gap, hem);
        }
        var mesh = new MeshDefinition();
        mesh.getRoot().addOrReplaceChild("pack", boxes, PartPose.ZERO);
        return LayerDefinition.create(mesh, 64, 32).bakeRoot();
    }

    @Override public void submit(PoseStack pose, SubmitNodeCollector collector, int light,
            AvatarRenderState state, float yaw, float pitch) {
        if (state.isInvisible || state.isSpectator || !Boolean.TRUE.equals(state.getData(WORN))) return;
        var model = state.chestEquipment.isEmpty() ? PACK : OVER_ARMOR;
        int overlay = Boolean.TRUE.equals(state.getData(HIGHLIGHT))
                ? OverlayTexture.pack(.35f, false) : OverlayTexture.NO_OVERLAY;
        pose.pushPose();
        getParentModel().body.translateAndRotate(pose);
        collector.submitModelPart(model, pose, RenderTypes.entityCutout(CANVAS), light, overlay, null);
        pose.popPose();
    }
}
