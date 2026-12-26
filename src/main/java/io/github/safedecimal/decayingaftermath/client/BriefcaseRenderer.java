package io.github.safedecimal.decayingaftermath.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

/** A single resolved item mesh, mounted in the local space of each occupied bone. */
public final class BriefcaseRenderer extends RenderLayer<AvatarRenderState, PlayerModel> {
    private static final RenderStateDataKey<Worn> CASES = RenderStateDataKey.create();
    public static final RenderStateDataKey<Integer> HIGHLIGHT = RenderStateDataKey.create();

    private static final Identifier MATERIAL = Identifier.fromNamespaceAndPath("abjection","textures/item/gman_briefcase.png");
    private static final ModelPart LEFT_STRAP = straps(1), RIGHT_STRAP = straps(-1);

    // Two leather loops with nickel keepers connect the outer panel to the thigh.
    private static ModelPart straps(int side) {
        var mesh = new MeshDefinition();
        var belt = CubeListBuilder.create();
        for (float y : new float[]{1.35f, 5.1f}) {
            belt.texOffs(180, 6).addBox(side*1.25f-2.5f, y, -2.65f, 5, 1, 5.3f)
                    .texOffs(180, 88).addBox(side*.25f-.5f, y-.125f, -2.8f, 1, 1.25f, .5f);
        }
        mesh.getRoot().addOrReplaceChild("belt",belt,PartPose.ZERO);
        return LayerDefinition.create(mesh,256,256).bakeRoot();
    }

    private record Worn(int mask, ItemStackRenderState model) {}
    private static final Worn EMPTY = new Worn(0, new ItemStackRenderState());

    public BriefcaseRenderer(RenderLayerParent<AvatarRenderState, PlayerModel> parent) {
        super(parent);
    }

    /** Resolve during extraction, so deferred rendering never reads the live inventory or world. */
    public static void extract(AvatarRenderState state, int mask, Item item) {
        state.setData(HIGHLIGHT, 0);
        if ((mask & 7) == 0 || state.isInvisible || state.isSpectator) {
            state.setData(CASES, EMPTY);
            return;
        }
        var client = Minecraft.getInstance();
        var model = new ItemStackRenderState();
        client.getItemModelResolver().updateForTopItem(model, new ItemStack(item),
                ItemDisplayContext.NONE, client.level, null, 0);
        state.setData(CASES, new Worn(mask, model));
    }

    @Override public void submit(PoseStack pose, SubmitNodeCollector collector, int light,
            AvatarRenderState state, float yaw, float pitch) {
        Worn worn = state.getData(CASES);
        if (worn == null || worn.mask == 0 || worn.model.isEmpty() || state.isInvisible || state.isSpectator) return;
        Integer highlight = state.getData(HIGHLIGHT);
        int lit = highlight == null ? 0 : highlight;
        PlayerModel player = getParentModel();
        if ((worn.mask & 1) != 0) {
            float clearance = state.chestEquipment.isEmpty() ? 4.22f : 5.22f;
            mount(pose, collector, light, worn.model, player.body, 0, 4.35f, clearance, 0, 17, .81f, (lit & 1) != 0);
        }
        // The player's anatomical left is +X. The handle points up, with the lid facing outward.
        if ((worn.mask & 2) != 0)
            mount(pose, collector, light, worn.model, player.leftLeg, 4.00f, 3.50f, 0, 98, 0, .55f, (lit & 2) != 0);
        if ((worn.mask & 4) != 0)
            mount(pose, collector, light, worn.model, player.rightLeg, -4.00f, 3.50f, 0, -98, 0, .55f, (lit & 4) != 0);
    }

    static void segment(String bone, AvatarRenderState state, PoseStack pose, SubmitNodeCollector out) {
        Worn worn=state.getData(CASES);
        if(worn==null||worn.model.isEmpty())return;
        int bit=switch(bone){
            case "upper_torso" -> 1;
            case "left_thigh" -> 2;
            case "right_thigh" -> 4;
            default -> 0;
        };
        if((worn.mask&bit)==0)return;
        if(bit==1)mount(pose,out,state.lightCoords,worn.model,null,0,4.35f,
                state.chestEquipment.isEmpty()?4.22f:5.22f,0,17,.81f,false);
        else {
            int sign=bit==2?1:-1;
            mount(pose,out,state.lightCoords,worn.model,null,4*sign,3.5f,0,98*sign,0,.55f,false);
        }
    }

    private static void mount(PoseStack pose, SubmitNodeCollector collector, int light, ItemStackRenderState model,
            ModelPart bone, float x, float y, float z, float yaw, float roll, float scale, boolean highlight) {
        var center = model.getModelBoundingBox().getCenter();
        pose.pushPose();
        if (bone != null) bone.translateAndRotate(pose);
        if (x != 0) collector.submitModelPart(x>0 ? LEFT_STRAP : RIGHT_STRAP,pose,
                RenderTypes.entityCutout(MATERIAL),light,OverlayTexture.NO_OVERLAY,null);
        pose.translate(x / 16, y / 16, z / 16);
        pose.rotateDegrees(Axis.YP, yaw);
        pose.rotateDegrees(Axis.ZP, roll);
        // Item coordinates are Y-up, while the avatar's Y axis points towards the feet.
        pose.scale(-scale, -scale, scale);
        pose.translate(-center.x(), -center.y(), -center.z());
        model.submit(pose, collector, light,
                highlight ? OverlayTexture.pack(.4f, false) : OverlayTexture.NO_OVERLAY, 0);
        pose.popPose();
    }
}
