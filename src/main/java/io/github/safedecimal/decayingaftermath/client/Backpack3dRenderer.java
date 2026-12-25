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

    // Minecraft skin grid, one texel per model unit. The seam offsets and deformations
    // lift the layers off each other without stretching their UV islands.
    static ModelPart bake(boolean armored) {
        int gap = armored ? 1 : 0;
        var boxes = CubeListBuilder.create();
        var inset = new CubeDeformation(-.0625f);
        var rim = new CubeDeformation(.125f);
        var hem = new CubeDeformation(.0625f);

        // Waxed canvas, reinforced base and the deep lid.
        boxes.texOffs(0, 0).addBox(-4, .625f, 1.75f + gap, 8, 11, 4, inset)
                .texOffs(26, 0).addBox(-4, 10.5f, 2 + gap, 8, 1, 4, rim)
                .texOffs(26, 6).addBox(-4, 2.375f, 2.1875f + gap, 8, 3, 5, rim);

        // Two intersecting prisms round off the blanket. Its bindings wrap both of them.
        boxes.texOffs(0, 16).addBox(-5, .5f, 5.1875f + gap, 10, 2, 3)
                .texOffs(27, 16).addBox(-5, 0, 5.6875f + gap, 10, 3, 2, inset);
        for (int side : new int[]{-1, 1}) {
            boxes.texOffs(54, 0).addBox(side * 3 - .5f, 0, 5.25f + gap, 1, 3, 3, rim);
            float strap = side * 2.75f - .5f;
            boxes.texOffs(54, 7).addBox(strap, 2.5f, 6.875f + gap, 1, 4, 1, inset)
                    .texOffs(59, 7).addBox(strap, 4.625f, 7.25f + gap, 1, 1, 1, rim);
            float pouch = side * 4 - 1;
            boxes.texOffs(0, 23).addBox(pouch, 5.625f, 2.875f + gap, 2, 5, 3)
                    .texOffs(11, 23).addBox(pouch, 5.25f, 2.8125f + gap, 2, 2, 3, rim);
        }

        // Front bellows pocket, folded edge and brass pull.
        boxes.texOffs(22, 23).addBox(-3, 6.6875f, 5.375f + gap, 6, 4, 2, inset)
                .texOffs(39, 23).addBox(-3, 6.0625f, 5.625f + gap, 6, 2, 2, hem)
                .texOffs(56, 23).addBox(-1, 7.375f, 7.25f + gap, 2, 1, 1, new CubeDeformation(-.125f));

        // The harness follows the chest armor. Its inner edges stay clear of the
        // R15 shoulder seams, both on slim and standard player models.
        for (float x : new float[]{-2.875f, 1.875f}) {
            boxes.texOffs(armored ? 15 : 0, 33).addBox(x, -.25f - gap, -2.75f - gap, 1, 1 + gap, 6 + 2 * gap, hem)
                    .texOffs(34, 33).addBox(x, .125f, -2.75f - gap, 1, 10, 1)
                    .texOffs(39, 33).addBox(x, 6.8125f, -3.0625f - gap, 1, 1, 1, new CubeDeformation(.09375f))
                    .texOffs(armored ? 15 : 0, 45).addBox(x, 9.125f, -2.75f - gap, 1, 1, 6 + 2 * gap, hem);
        }
        boxes.texOffs(44, 33).addBox(-2, 4.25f, -3.0625f - gap, 4, 1, 1)
                .texOffs(55, 33).addBox(-.5f, 4.25f, -3.25f - gap, 1, 1, 1, hem);
        var mesh = new MeshDefinition();
        mesh.getRoot().addOrReplaceChild("pack", boxes, PartPose.ZERO);
        return LayerDefinition.create(mesh, 64, 64).bakeRoot();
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
