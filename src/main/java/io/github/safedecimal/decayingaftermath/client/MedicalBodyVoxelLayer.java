package io.github.safedecimal.decayingaftermath.client;

import com.mojang.blaze3d.vertex.PoseStack;
import io.github.safedecimal.decayingaftermath.compat.ClientMedicalVisuals;
import io.github.safedecimal.decayingaftermath.compat.MedicalVisualPayload;
import io.github.safedecimal.decayingaftermath.medical.BodyPart;
import net.minecraft.client.Minecraft;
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
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

/**
 * 3D Minecraft voxel medical overlays on player bodies:
 * - Severed limb stumps (bloody flesh, protruding bone voxel, torso bloodstain)
 * - Clean and blood-soaked bandages (with non-symmetric random placement)
 * - Wooden splints & straps
 * - Tourniquets with windlass
 * - Open wounds, cuts, and severe burn patches
 */
public final class MedicalBodyVoxelLayer extends RenderLayer<AvatarRenderState, PlayerModel> {
    private static final Identifier ATLAS = Identifier.fromNamespaceAndPath("abjection", "textures/entity/medical_voxels.png");
    private static final int TEX_W = 128, TEX_H = 128;

    private record PartJitter(float dy, float dx, float dz, float rollRad, int lastMask) { }
    private static final Map<Long, PartJitter> RANDOM_PLACEMENTS = new HashMap<>();

    private static PartJitter jitterFor(int entityId, BodyPart part, int mask) {
        if (RANDOM_PLACEMENTS.size() > 512) RANDOM_PLACEMENTS.clear();
        long key = ((long) entityId << 4) | (part.ordinal() & 0xF);
        int relevant = mask & (MedicalVisualPayload.FLAG_BANDAGED | MedicalVisualPayload.FLAG_OPEN_WOUND
                | MedicalVisualPayload.FLAG_BLEEDING | MedicalVisualPayload.FLAG_SPLINTED | MedicalVisualPayload.FLAG_TOURNIQUET);
        PartJitter existing = RANDOM_PLACEMENTS.get(key);
        if (existing != null && existing.lastMask() == relevant) return existing;
        // Genuine non-scripted random wrap/wound shift so left and right limbs never look mirrored.
        var rng = ThreadLocalRandom.current();
        float dy = (rng.nextFloat() * 2f - 1f) * 0.14f;
        float dx = (rng.nextFloat() * 2f - 1f) * 0.025f;
        float dz = (rng.nextFloat() * 2f - 1f) * 0.025f;
        float roll = (rng.nextFloat() * 2f - 1f) * 0.075f;
        PartJitter created = new PartJitter(dy, dx, dz, roll, relevant);
        RANDOM_PLACEMENTS.put(key, created);
        return created;
    }

    private final boolean slim;
    private final ModelPart headBandageClean, headBandageMixed, headBandageBloody, headWound, headBurn;
    private final ModelPart torsoBandageClean, torsoBandageMixed, torsoBandageBloody, torsoWound, torsoBurn;
    private final ModelPart armBandageClean, armBandageMixed, armBandageBloody, armSplint, armTourniquet, armWound, armBurn;
    private final ModelPart legBandageClean, legBandageMixed, legBandageBloody, legSplint, legTourniquet, legWound, legBurn;
    private final ModelPart rightArmStump, leftArmStump, rightLegStump, leftLegStump;
    private final ModelPart rightArmStumpBandageClean, rightArmStumpBandageBloody;
    private final ModelPart leftArmStumpBandageClean, leftArmStumpBandageBloody;
    private final ModelPart rightLegStumpBandageClean, rightLegStumpBandageBloody;
    private final ModelPart leftLegStumpBandageClean, leftLegStumpBandageBloody;

    public MedicalBodyVoxelLayer(RenderLayerParent<AvatarRenderState, PlayerModel> parent, boolean slim) {
        super(parent);
        this.slim = slim;
        int armW = slim ? 3 : 4;

        // Multi-strip angled bandages (3-4 overlapping gauze wraps at varied angles so wraps look uneven & organic)
        // Head overlays (head cube is -4,-8,-4, 8x8x8)
        headBandageClean = buildLayeredBandage(-4f, -6.4f, -4f, 8, 8, 2, 0, false);
        headBandageMixed = buildLayeredBandage(-4f, -6.4f, -4f, 8, 8, 2, 1, false);
        headBandageBloody = buildLayeredBandage(-4f, -6.4f, -4f, 8, 8, 2, 2, false);
        headWound = boxPart(-3f, -5.4f, -4.28f, 6, 3, 1, 0f, 64, 32);
        headBurn = boxPart(-3.5f, -7.5f, -4.25f, 5, 4, 2, 0.05f, 96, 32);

        // Torso overlays (body cube is -4,0,-2, 8x12x4)
        torsoBandageClean = buildLayeredBandage(-4f, 1.5f, -2f, 8, 4, 2, 0, false);
        torsoBandageMixed = buildLayeredBandage(-4f, 1.5f, -2f, 8, 4, 2, 1, false);
        torsoBandageBloody = buildLayeredBandage(-4f, 1.5f, -2f, 8, 4, 2, 2, false);
        torsoWound = boxPart(-3f, 3f, -2.28f, 7, 3, 1, 0f, 72, 32);
        torsoBurn = boxPart(-3.5f, 1.5f, -2.22f, 6, 6, 4, 0.1f, 96, 32);

        // Arm overlays (4 overlapping angled strips + tucked gauze tail)
        float aMinX = slim ? -1.5f : -2.0f;
        armBandageClean = buildLayeredBandage(aMinX, 1.2f, -2f, armW, 4, 2, 0, true);
        armBandageMixed = buildLayeredBandage(aMinX, 1.2f, -2f, armW, 4, 2, 1, true);
        armBandageBloody = buildLayeredBandage(aMinX, 1.2f, -2f, armW, 4, 2, 2, true);
        armSplint = buildSplint(aMinX, armW, 1.5f, 9f);
        armTourniquet = buildTourniquet(aMinX, armW, 0.5f);
        armWound = boxPart(aMinX, 3.2f, -2.28f, armW, 3, 1, 0f, 80, 32);
        armBurn = boxPart(aMinX, 1f, -2f, armW, 6, 4, 0.14f, 96, 32);

        // Leg overlays (4 overlapping angled strips + tucked gauze tail)
        legBandageClean = buildLayeredBandage(-2f, 2.2f, -2f, 4, 4, 2, 0, true);
        legBandageMixed = buildLayeredBandage(-2f, 2.2f, -2f, 4, 4, 2, 1, true);
        legBandageBloody = buildLayeredBandage(-2f, 2.2f, -2f, 4, 4, 2, 2, true);
        legSplint = buildSplint(-2f, 4, 2f, 9f);
        legTourniquet = buildTourniquet(-2f, 4, 1f);
        legWound = boxPart(-2f, 4.3f, -2.28f, 4, 3, 1, 0f, 88, 32);
        legBurn = boxPart(-2f, 2f, -2f, 4, 6, 4, 0.14f, 96, 32);

        // Severed stumps attached to body coordinate space (torso: x=-4..4, y=0..12, z=-2..2)
        rightArmStump = buildArmStump(true, armW);
        leftArmStump = buildArmStump(false, armW);
        rightLegStump = buildLegStump(true);
        leftLegStump = buildLegStump(false);

        rightArmStumpBandageClean = buildStumpBandage(-4.08f - armW, -0.05f, -2f, armW, 4, 0);
        rightArmStumpBandageBloody = buildStumpBandage(-4.08f - armW, -0.05f, -2f, armW, 4, 2);
        leftArmStumpBandageClean = buildStumpBandage(4.08f, -0.05f, -2f, armW, 4, 0);
        leftArmStumpBandageBloody = buildStumpBandage(4.08f, -0.05f, -2f, armW, 4, 2);

        rightLegStumpBandageClean = buildStumpBandage(-4.02f, 12.02f, -2f, 4, 4, 0);
        rightLegStumpBandageBloody = buildStumpBandage(-4.02f, 12.02f, -2f, 4, 4, 2);
        leftLegStumpBandageClean = buildStumpBandage(0.02f, 12.02f, -2f, 4, 4, 0);
        leftLegStumpBandageBloody = buildStumpBandage(0.02f, 12.02f, -2f, 4, 4, 2);
    }

    @Override
    public void submit(PoseStack poseStack, SubmitNodeCollector collector, int light,
            AvatarRenderState state, float yRot, float xRot) {
        if (state.isInvisible) return;
        Minecraft client = Minecraft.getInstance();
        if (client.level == null) return;
        Entity entity = client.level.getEntity(state.id);
        if (!(entity instanceof LivingEntity living)) return;

        var visual = ClientMedicalVisuals.forLiving(living);
        if (visual == null) return;

        PlayerModel model = getParentModel();
        var renderType = RenderTypes.entityCutout(ATLAS);

        for (BodyPart part : BodyPart.values()) {
            int flags = visual.flags(part.ordinal());
            if (flags == 0) continue;

            boolean amputated = (flags & MedicalVisualPayload.FLAG_AMPUTATED) != 0;
            boolean bandaged = (flags & MedicalVisualPayload.FLAG_BANDAGED) != 0;
            boolean soaked = (flags & MedicalVisualPayload.FLAG_BANDAGE_SOAKED) != 0;
            boolean heavySoak = (flags & MedicalVisualPayload.FLAG_BANDAGE_HEAVY_SOAK) != 0;
            int soakStage = heavySoak ? 2 : (soaked ? 1 : 0);
            boolean splinted = (flags & MedicalVisualPayload.FLAG_SPLINTED) != 0;
            boolean tourniquet = (flags & MedicalVisualPayload.FLAG_TOURNIQUET) != 0;
            boolean wound = !bandaged
                    && (flags & (MedicalVisualPayload.FLAG_OPEN_WOUND | MedicalVisualPayload.FLAG_BLEEDING)) != 0;
            boolean burn = (flags & MedicalVisualPayload.FLAG_BURN) != 0;

            if (amputated && part.isLimb()) {
                poseStack.pushPose();
                model.body.translateAndRotate(poseStack);
                ModelPart stump = switch (part) {
                    case RIGHT_ARM -> rightArmStump;
                    case LEFT_ARM -> leftArmStump;
                    case RIGHT_LEG -> rightLegStump;
                    case LEFT_LEG -> leftLegStump;
                    default -> null;
                };
                if (stump != null) {
                    collector.submitModelPart(stump, poseStack, renderType, light, OverlayTexture.NO_OVERLAY, null);
                }
                if (bandaged) {
                    ModelPart stumpWrap = switch (part) {
                        case RIGHT_ARM -> soaked ? rightArmStumpBandageBloody : rightArmStumpBandageClean;
                        case LEFT_ARM -> soaked ? leftArmStumpBandageBloody : leftArmStumpBandageClean;
                        case RIGHT_LEG -> soaked ? rightLegStumpBandageBloody : rightLegStumpBandageClean;
                        case LEFT_LEG -> soaked ? leftLegStumpBandageBloody : leftLegStumpBandageClean;
                        default -> null;
                    };
                    if (stumpWrap != null) {
                        collector.submitModelPart(stumpWrap, poseStack, renderType, light, OverlayTexture.NO_OVERLAY, null);
                    }
                }
                poseStack.popPose();
                continue;
            }

            ModelPart anchor = switch (part) {
                case HEAD -> model.head;
                case TORSO -> model.body;
                case RIGHT_ARM -> model.rightArm;
                case LEFT_ARM -> model.leftArm;
                case RIGHT_LEG -> model.rightLeg;
                case LEFT_LEG -> model.leftLeg;
            };
            poseStack.pushPose();
            anchor.translateAndRotate(poseStack);
            if (part == BodyPart.RIGHT_ARM) poseStack.translate(slim ? -0.03125f : -0.0625f, 0f, 0f);
            else if (part == BodyPart.LEFT_ARM) poseStack.translate(slim ? 0.03125f : 0.0625f, 0f, 0f);

            PartJitter jitter = jitterFor(state.id, part, flags);

            if (burn) {
                collector.submitModelPart(burnPart(part), poseStack, renderType, light, OverlayTexture.NO_OVERLAY, null);
            }
            if (wound) {
                poseStack.pushPose();
                poseStack.translate(jitter.dx(), jitter.dy() * 0.8f, jitter.dz());
                collector.submitModelPart(woundPart(part), poseStack, renderType, light, OverlayTexture.NO_OVERLAY, null);
                poseStack.popPose();
            }
            if (bandaged) {
                poseStack.pushPose();
                poseStack.translate(0f, jitter.dy(), 0f);
                poseStack.rotate(com.mojang.math.Axis.ZP, jitter.rollRad());
                collector.submitModelPart(bandagePart(part, soakStage), poseStack, renderType, light, OverlayTexture.NO_OVERLAY, null);
                poseStack.popPose();
            }
            if (splinted && part.isLimb()) {
                collector.submitModelPart(part == BodyPart.LEFT_ARM || part == BodyPart.RIGHT_ARM ? armSplint : legSplint,
                        poseStack, renderType, light, OverlayTexture.NO_OVERLAY, null);
            }
            if (tourniquet && part.isLimb()) {
                poseStack.pushPose();
                poseStack.translate(0f, jitter.dy() * 0.4f, 0f);
                collector.submitModelPart(part == BodyPart.LEFT_ARM || part == BodyPart.RIGHT_ARM ? armTourniquet : legTourniquet,
                        poseStack, renderType, light, OverlayTexture.NO_OVERLAY, null);
                poseStack.popPose();
            }
            poseStack.popPose();
        }
    }

    private ModelPart bandagePart(BodyPart part, int soakStage) {
        return switch (part) {
            case HEAD -> soakStage == 2 ? headBandageBloody : soakStage == 1 ? headBandageMixed : headBandageClean;
            case TORSO -> soakStage == 2 ? torsoBandageBloody : soakStage == 1 ? torsoBandageMixed : torsoBandageClean;
            case LEFT_ARM, RIGHT_ARM -> soakStage == 2 ? armBandageBloody : soakStage == 1 ? armBandageMixed : armBandageClean;
            case LEFT_LEG, RIGHT_LEG -> soakStage == 2 ? legBandageBloody : soakStage == 1 ? legBandageMixed : legBandageClean;
        };
    }

    /** Builds 4 overlapping gauze strips at different angles + optional loose end so wraps never look boxy or flat. */
    private static ModelPart buildLayeredBandage(float minX, float minY, float minZ, int w, int d,
            int stripH, int soakStage, boolean withLooseTail) {
        MeshDefinition mesh = new MeshDefinition();
        var root = mesh.getRoot();
        float cx = minX + w * 0.5f;
        float cz = minZ + d * 0.5f;
        float[] yOffsets = { 0.0f, 1.35f, 2.7f, 4.05f };
        float[] zRolls = { 0.11f, -0.14f, 0.08f, -0.10f };
        float[] xTilts = { -0.06f, 0.08f, -0.05f, 0.07f };
        float[] inflates = { 0.27f, 0.34f, 0.41f, 0.48f };

        for (int s = 0; s < 4; s++) {
            boolean bloody = soakStage == 2 || (soakStage == 1 && (s == 1 || s == 2));
            int u = bloody ? 32 : 0;
            root.addOrReplaceChild("wrap_" + s,
                    CubeListBuilder.create().texOffs(u, 0)
                            .addBox(-w * 0.5f, -stripH * 0.5f, -d * 0.5f, w, stripH, d, new CubeDeformation(inflates[s])),
                    PartPose.offsetAndRotation(cx, minY + yOffsets[s] + stripH * 0.5f, cz, xTilts[s], 0f, zRolls[s]));
        }
        if (withLooseTail) {
            int tailU = soakStage >= 1 ? 32 : 0;
            root.addOrReplaceChild("tail",
                    CubeListBuilder.create().texOffs(tailU, 0)
                            .addBox(-0.6f, 0f, -0.3f, 1, 2, 1, new CubeDeformation(0.08f)),
                    PartPose.offsetAndRotation(cx + w * 0.42f, minY + 3.6f, cz - d * 0.48f, -0.18f, 0f, 0.24f));
        }
        return LayerDefinition.create(mesh, TEX_W, TEX_H).bakeRoot();
    }

    /** 3-strip uneven bandage cap for amputated shoulder/hip stumps. */
    private static ModelPart buildStumpBandage(float minX, float minY, float minZ, int w, int d, int soakStage) {
        MeshDefinition mesh = new MeshDefinition();
        var root = mesh.getRoot();
        float cx = minX + w * 0.5f;
        float cz = minZ + d * 0.5f;
        float[] yOffsets = { 0.0f, 1.0f, 2.0f };
        float[] zRolls = { 0.09f, -0.12f, 0.06f };
        float[] inflates = { 0.20f, 0.27f, 0.34f };
        int u = soakStage >= 1 ? 32 : 0;
        for (int s = 0; s < 3; s++) {
            root.addOrReplaceChild("stump_wrap_" + s,
                    CubeListBuilder.create().texOffs(u, 0)
                            .addBox(-w * 0.5f, -0.6f, -d * 0.5f, w, 1, d, new CubeDeformation(inflates[s])),
                    PartPose.offsetAndRotation(cx, minY + yOffsets[s] + 0.6f, cz, 0.04f * (s - 1), 0f, zRolls[s]));
        }
        return LayerDefinition.create(mesh, TEX_W, TEX_H).bakeRoot();
    }

    private ModelPart woundPart(BodyPart part) {
        return switch (part) {
            case HEAD -> headWound;
            case TORSO -> torsoWound;
            case LEFT_ARM, RIGHT_ARM -> armWound;
            case LEFT_LEG, RIGHT_LEG -> legWound;
        };
    }

    private ModelPart burnPart(BodyPart part) {
        return switch (part) {
            case HEAD -> headBurn;
            case TORSO -> torsoBurn;
            case LEFT_ARM, RIGHT_ARM -> armBurn;
            case LEFT_LEG, RIGHT_LEG -> legBurn;
        };
    }

    private static ModelPart boxPart(float x, float y, float z, int w, int h, int d, float inflate, int u, int v) {
        MeshDefinition mesh = new MeshDefinition();
        mesh.getRoot().addOrReplaceChild("box",
                CubeListBuilder.create().texOffs(u, v).addBox(x, y, z, w, h, d, new CubeDeformation(inflate)),
                PartPose.ZERO);
        return LayerDefinition.create(mesh, TEX_W, TEX_H).bakeRoot();
    }

    private static ModelPart buildSplint(float minX, int w, float topY, float len) {
        MeshDefinition mesh = new MeshDefinition();
        var root = mesh.getRoot();
        root.addOrReplaceChild("rod_outer",
                CubeListBuilder.create().texOffs(64, 0).addBox(minX - 0.65f, topY, -1f, 1, len, 2),
                PartPose.ZERO);
        root.addOrReplaceChild("rod_inner",
                CubeListBuilder.create().texOffs(64, 0).addBox(minX + w - 0.35f, topY, -1f, 1, len, 2),
                PartPose.ZERO);
        root.addOrReplaceChild("strap_top",
                CubeListBuilder.create().texOffs(96, 0).addBox(minX, topY + 1.2f, -2f, w, 1, 4, new CubeDeformation(0.36f)),
                PartPose.ZERO);
        root.addOrReplaceChild("strap_bot",
                CubeListBuilder.create().texOffs(96, 0).addBox(minX, topY + len - 2.2f, -2f, w, 1, 4, new CubeDeformation(0.36f)),
                PartPose.ZERO);
        return LayerDefinition.create(mesh, TEX_W, TEX_H).bakeRoot();
    }

    private static ModelPart buildTourniquet(float minX, int w, float topY) {
        MeshDefinition mesh = new MeshDefinition();
        var root = mesh.getRoot();
        root.addOrReplaceChild("band",
                CubeListBuilder.create().texOffs(96, 0).addBox(minX, topY, -2f, w, 2, 4, new CubeDeformation(0.38f)),
                PartPose.ZERO);
        root.addOrReplaceChild("windlass",
                CubeListBuilder.create().texOffs(64, 0).addBox(minX + w * 0.5f - 0.5f, topY - 0.6f, -2.75f, 1, 3, 1),
                PartPose.ZERO);
        return LayerDefinition.create(mesh, TEX_W, TEX_H).bakeRoot();
    }

    private static ModelPart buildArmStump(boolean right, int armW) {
        MeshDefinition mesh = new MeshDefinition();
        var root = mesh.getRoot();
        float xStump = right ? -4.06f - armW : 4.06f;
        float xStain = right ? -4.16f : 4.06f;
        float xBone = right ? -4.06f - armW * 0.5f - 0.5f : 4.06f + armW * 0.5f - 0.5f;

        // Bloody severed shoulder cap (strictly outside torso x=-4..+4 so zero z-fighting)
        root.addOrReplaceChild("flesh",
                CubeListBuilder.create().texOffs(0, 32).addBox(xStump, 0.1f, -1.9f, armW, 3, 4),
                PartPose.ZERO);
        // Protruding jagged bone voxel
        root.addOrReplaceChild("bone",
                CubeListBuilder.create().texOffs(32, 32).addBox(xBone, 2.8f, -0.6f, 1, 2, 1),
                PartPose.ZERO);
        // Bloodstain dripping down the side of the torso
        root.addOrReplaceChild("torso_stain",
                CubeListBuilder.create().texOffs(0, 32).addBox(xStain, 0.8f, -1.5f, 1, 6, 3),
                PartPose.ZERO);
        return LayerDefinition.create(mesh, TEX_W, TEX_H).bakeRoot();
    }

    private static ModelPart buildLegStump(boolean right) {
        MeshDefinition mesh = new MeshDefinition();
        var root = mesh.getRoot();
        float xLeg = right ? -4.02f : 0.02f;
        // Bloody hip/thigh stump strictly below torso y=12
        root.addOrReplaceChild("flesh",
                CubeListBuilder.create().texOffs(0, 32).addBox(xLeg, 12.05f, -1.9f, 4, 3, 4),
                PartPose.ZERO);
        // Protruding femur bone voxel
        root.addOrReplaceChild("bone",
                CubeListBuilder.create().texOffs(32, 32).addBox(xLeg + 1.5f, 14.8f, -0.6f, 1, 2, 1),
                PartPose.ZERO);
        // Bloodstain on lower torso hip front/back
        root.addOrReplaceChild("hip_stain",
                CubeListBuilder.create().texOffs(0, 32).addBox(xLeg + 0.5f, 9.2f, -2.12f, 3, 3, 4, new CubeDeformation(0.06f)),
                PartPose.ZERO);
        return LayerDefinition.create(mesh, TEX_W, TEX_H).bakeRoot();
    }
}
