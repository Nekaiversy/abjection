package io.github.safedecimal.decayingaftermath.anatomy;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import io.github.safedecimal.decayingaftermath.medical.BodyPart;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.SharedConstants;
import net.minecraft.client.model.animal.cow.CowModel;
import net.minecraft.client.model.animal.dolphin.DolphinModel;
import net.minecraft.client.model.animal.fish.*;
import net.minecraft.client.model.animal.frog.TadpoleModel;
import net.minecraft.client.model.animal.squid.SquidModel;
import net.minecraft.client.model.geom.LayerDefinitions;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.monster.warden.WardenModel;
import net.minecraft.client.model.npc.VillagerModel;
import net.minecraft.client.renderer.entity.state.*;
import net.minecraft.server.Bootstrap;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ModelRigTest {
    private static final double EPSILON = 0.00002;
    private static final Vec3 ORIGIN = new Vec3(87345.125, 64.25, -93542.375);
    private static Map<ModelLayerLocation, LayerDefinition> layers;

    @BeforeAll static void loadVanillaModels() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        layers = LayerDefinitions.createRoots();
    }

    @Test void humanoidStrideAndRaisedZombieArmsMatchTheAnimatedCubes() {
        for (float pos:new float[]{0,2.5f,5.2f}) {
            var zombie=new ZombieRenderState();
            var skeleton=new SkeletonRenderState();
            for (HumanoidRenderState state:new HumanoidRenderState[]{zombie,skeleton}) {
                state.ageInTicks=43.75f;
                state.walkAnimationSpeed=.72f;
                state.walkAnimationPos=pos;
                state.speedValue=1;
                state.yRot=-18;
                state.xRot=12;
            }
            var root=layers.get(ModelLayers.ZOMBIE).bakeRoot();
            new net.minecraft.client.model.monster.zombie.ZombieModel<>(root).setupAnim(zombie);
            compareToVanilla("ZOMBIE",root,47,1,ModelRig.Gait.ZOMBIE,zombie);
            root=layers.get(ModelLayers.SKELETON).bakeRoot();
            new net.minecraft.client.model.monster.skeleton.SkeletonModel<>(root).setupAnim(skeleton);
            compareToVanilla("SKELETON",root,-115,1,ModelRig.Gait.HUMANOID,skeleton);
        }
    }

    @Test void spiderLegsUseAllFourPhaseOffsetsAndGolemsUseTriangleWave() {
        for(float phase:new float[]{1.5f,6.75f}) {
            var state=new IronGolemRenderState();
            state.walkAnimationPos=phase;
            state.walkAnimationSpeed=.8f;
            state.xRot=9;
            var root=layers.get(ModelLayers.IRON_GOLEM).bakeRoot();
            new net.minecraft.client.model.animal.golem.IronGolemModel(root).setupAnim(state);
            compareToVanilla("IRON_GOLEM",root,15,1,ModelRig.Gait.IRON_GOLEM,state);
            root=layers.get(ModelLayers.SPIDER).bakeRoot();
            new net.minecraft.client.model.monster.spider.SpiderModel(root).setupAnim(state);
            compareToVanilla("SPIDER",root,-71,1,ModelRig.Gait.SPIDER,state);
        }
    }

    @Test void nearMissStaysOnTheRotatedSurfaceAndCannotExtendTheRay() {
        var arm=new Segment("arm",BodyPart.LEFT_ARM,-1,ORIGIN,new Vec3(.1,.3,.1),new Quaternionf().rotateZ(.6f));
        var parts=java.util.List.of(arm);
        var eye=arm.toWorld(new Vec3(.18,0,-2));
        var end=arm.toWorld(new Vec3(.18,0,2));
        assertNull(Anatomy.clip(parts,eye,end));
        var hit=Anatomy.clip(parts,eye,end,.12);
        assertNotNull(hit);
        assertEquals(.1,arm.toLocal(hit.point()).x,1e-5);
        assertNull(Anatomy.clip(parts,eye,eye.lerp(end,.4),.12));
        assertNull(Anatomy.clip(parts,eye,end,.06));
    }

    @Test void cowHitboxesMatchAdultAndCalfModelsThroughTurnsAndWalking() {
        checkCow("COW", ModelLayers.COW, 0, 1);
        checkCow("COLD_COW", ModelLayers.COLD_COW, 125, 1.35f);
        checkCow("WARM_COW_BABY", ModelLayers.WARM_COW_BABY, -70, .8f);
    }

    private static void checkCow(String layer, ModelLayerLocation location, float yaw, float scale) {
        ModelPart root = layers.get(location).bakeRoot();
        var state = new LivingEntityRenderState();
        state.walkAnimationPos = 3.25f;
        state.walkAnimationSpeed = .31f;
        state.yRot = 32;
        state.xRot = -20;
        new CowModel(root).setupAnim(state);
        var segments = compareToVanilla(layer, root, yaw, scale, ModelRig.Gait.QUADRUPED, state);
        Segment head = segments.values().stream().filter(s -> s.part() == BodyPart.HEAD).findFirst().orElseThrow();
        Vec3 forward = new Vec3(0, 0, 1).yRot(-yaw * Mth.DEG_TO_RAD);
        assertTrue(head.center().subtract(segments.get("/body").center()).dot(forward) > 0);
        assertEquals(4, segments.values().stream().filter(s -> s.name().endsWith("_leg")).count());
    }

    @Test void wardenHeadAndLimbsMatchTheNestedVanillaModelAtRestAndInMotion() {
        for (float walkSpeed : new float[]{0, .39f}) {
            ModelPart root = layers.get(ModelLayers.WARDEN).bakeRoot();
            var state = new WardenRenderState();
            state.ageInTicks = 23.5f;
            state.walkAnimationPos = 1.75f;
            state.walkAnimationSpeed = walkSpeed;
            state.yRot = -47;
            state.xRot = 19;
            new WardenModel(root).setupAnim(state);
            var segments = compareToVanilla("WARDEN", root, 83, 1, ModelRig.Gait.WARDEN, state);
            var head = segments.values().stream().filter(s -> s.name().endsWith("/head")).findFirst().orElseThrow();
            var leg = segments.values().stream().filter(s -> s.name().endsWith("/left_leg")).findFirst().orElseThrow();
            assertTrue(head.center().y > ORIGIN.y + 2);
            assertTrue(leg.center().y > ORIGIN.y && leg.center().y < ORIGIN.y + 1);
        }
    }

    @Test void walkingKeepsFoldedArmsAtTheChestAndMatchesBothVillagerLegs() {
        for (boolean baby : new boolean[]{false,true}) {
            var root=layers.get(baby ? ModelLayers.VILLAGER_BABY : ModelLayers.VILLAGER).bakeRoot();
            var model=new VillagerModel(root);
            for (float phase : new float[]{0,1.7f,4.1f}) {
                var state=new VillagerRenderState();
                state.walkAnimationPos=phase;
                state.walkAnimationSpeed=.85f;
                state.yRot=23;
                state.xRot=-8;
                model.setupAnim(state);
                var pose=compareToVanilla(baby ? "VILLAGER_BABY" : "VILLAGER",root,51,.9375f,
                        ModelRig.Gait.VILLAGER,state);
                assertTrue(pose.keySet().stream().anyMatch(key -> key.startsWith("/arms")));
                assertTrue(pose.containsKey("/left_leg") && pose.containsKey("/right_leg"));
            }
        }
    }

    @Test void allayAndArmadilloBindPosesUseTheSameWorldAxes() {
        var state = new LivingEntityRenderState();
        compareToVanilla("ALLAY", layers.get(ModelLayers.ALLAY).bakeRoot(),
                152, 1, ModelRig.Gait.GENERIC, state);
        compareToVanilla("ARMADILLO", layers.get(ModelLayers.ARMADILLO).bakeRoot(),
                -91, 1, ModelRig.Gait.GENERIC, state);
    }

    @Test void squidMantleAndEveryTentacleFollowTheRendererPivot() {
        for (boolean baby : new boolean[]{false,true}) for (float phase : new float[]{0,.35f,1}) {
            String layer = baby ? "GLOW_SQUID_BABY" : "SQUID";
            var root = layers.get(baby ? ModelLayers.GLOW_SQUID_BABY : ModelLayers.SQUID).bakeRoot();
            var state = new SquidRenderState();
            state.isBaby = baby;
            state.xBodyRot = -82 * phase;
            state.zBodyRot = 139 * phase;
            state.tentacleAngle = 1.27f * phase;
            new SquidModel(root).setupAnim(state);
            var aquatic = new AquaticPose(AquaticPose.Kind.SQUID,true,baby,false,
                    state.xBodyRot,state.zBodyRot,state.tentacleAngle);
            var segments = compareToVanilla(layer,root,-36,1.37f,ModelRig.Gait.GENERIC,state,aquatic,stack -> {
                stack.translate(0,baby ? .25f : .5f,0);
                stack.rotate(Axis.YP.rotationDegrees(216));
                stack.rotate(Axis.XP.rotationDegrees(state.xBodyRot));
                stack.rotate(Axis.YP.rotationDegrees(state.zBodyRot));
                stack.translate(0,baby ? -.6f : -1.2f,0);
            });
            assertEquals(8,segments.keySet().stream().filter(k -> k.contains("tentacle")).count());
        }
    }

    @Test void animatedFinsAndTailsMatchEachFishLayerInWaterAndOnLand() {
        for (boolean water : new boolean[]{true,false}) for (float age : new float[]{4.25f,17.75f}) {
            fish("COD",ModelLayers.COD,AquaticPose.Kind.COD,water,age);
            fish("TROPICAL_FISH_SMALL",ModelLayers.TROPICAL_FISH_SMALL,AquaticPose.Kind.TROPICAL,water,age);
            fish("TROPICAL_FISH_LARGE",ModelLayers.TROPICAL_FISH_LARGE,AquaticPose.Kind.TROPICAL,water,age);
            fish("SALMON_SMALL",ModelLayers.SALMON_SMALL,AquaticPose.Kind.SALMON,water,age);
            fish("SALMON",ModelLayers.SALMON,AquaticPose.Kind.SALMON,water,age);
            fish("SALMON_LARGE",ModelLayers.SALMON_LARGE,AquaticPose.Kind.SALMON,water,age);
            fish("PUFFERFISH_SMALL",ModelLayers.PUFFERFISH_SMALL,AquaticPose.Kind.PUFFER,water,age);
            fish("PUFFERFISH_MEDIUM",ModelLayers.PUFFERFISH_MEDIUM,AquaticPose.Kind.PUFFER,water,age);
            fish("PUFFERFISH_BIG",ModelLayers.PUFFERFISH_BIG,AquaticPose.Kind.PUFFER,water,age);
            fish("TADPOLE",ModelLayers.TADPOLE,AquaticPose.Kind.TADPOLE,water,age);
            fish("DOLPHIN",ModelLayers.DOLPHIN,AquaticPose.Kind.DOLPHIN,water,age);
        }
    }

    private static void fish(String layer, ModelLayerLocation location, AquaticPose.Kind kind, boolean water, float age) {
        var root = layers.get(location).bakeRoot();
        LivingEntityRenderState state = switch (kind) {
            case SALMON -> new SalmonRenderState();
            case TROPICAL -> new TropicalFishRenderState();
            case DOLPHIN -> new DolphinRenderState();
            default -> new LivingEntityRenderState();
        };
        state.ageInTicks = age;
        state.isInWater = water;
        state.yRot = -27;
        state.xRot = 13;
        state.walkAnimationSpeed = .45f;
        switch (layer) {
            case "COD" -> new CodModel(root).setupAnim(state);
            case "SALMON", "SALMON_SMALL", "SALMON_LARGE" -> new SalmonModel(root).setupAnim((SalmonRenderState)state);
            case "TROPICAL_FISH_SMALL" -> new TropicalFishSmallModel(root).setupAnim((TropicalFishRenderState)state);
            case "TROPICAL_FISH_LARGE" -> new TropicalFishLargeModel(root).setupAnim((TropicalFishRenderState)state);
            case "PUFFERFISH_SMALL" -> new PufferfishSmallModel(root).setupAnim(state);
            case "PUFFERFISH_MEDIUM" -> new PufferfishMidModel(root).setupAnim(state);
            case "PUFFERFISH_BIG" -> new PufferfishBigModel(root).setupAnim(state);
            case "TADPOLE" -> new TadpoleModel(root).setupAnim(state);
            case "DOLPHIN" -> {
                ((DolphinRenderState)state).isMoving = water;
                new DolphinModel(root).setupAnim((DolphinRenderState)state);
            }
        }
        var aquatic = new AquaticPose(kind,water,false,water,0,0,0);
        var parts = compareToVanilla(layer,root,71,.87f,ModelRig.Gait.GENERIC,state,aquatic,stack -> {
            if (kind == AquaticPose.Kind.PUFFER) stack.translate(0,Mth.cos(age*.05f)*.08f,0);
            stack.rotate(Axis.YP.rotationDegrees(109));
            if (kind == AquaticPose.Kind.SALMON || kind == AquaticPose.Kind.COD || kind == AquaticPose.Kind.TROPICAL) {
                boolean flop = kind == AquaticPose.Kind.SALMON && !water;
                stack.rotate(Axis.YP.rotationDegrees((flop ? 1.3f : 1f)*4.3f*Mth.sin((flop ? 1.7f : 1f)*.6f*age)));
                if (!water) {
                    if (kind == AquaticPose.Kind.COD) stack.translate(.1f,.1f,-.1f);
                    else stack.translate(.2f,.1f,0);
                    stack.rotate(Axis.ZP.rotationDegrees(90));
                }
            }
        });
        assertTrue(parts.size() > 1,layer);
    }

    private static Map<String, Segment> compareToVanilla(String layer, ModelPart root, float yaw, float scale,
                                                          ModelRig.Gait gait, LivingEntityRenderState state) {
        return compareToVanilla(layer,root,yaw,scale,gait,state,null,stack -> stack.rotate(Axis.YP.rotationDegrees(180-yaw)));
    }

    private static Map<String, Segment> compareToVanilla(String layer, ModelPart root, float yaw, float scale,
            ModelRig.Gait gait, LivingEntityRenderState state, AquaticPose aquatic,
            java.util.function.Consumer<PoseStack> rotate) {
        var motion = new ModelRig.Motion(state.yRot * Mth.DEG_TO_RAD, state.xRot * Mth.DEG_TO_RAD, 0,
                state.walkAnimationPos, state.walkAnimationSpeed, state.ageInTicks);
        var frame = new Quaternionf().rotationY(-yaw * Mth.DEG_TO_RAD);
        Map<String, Segment> segments = new HashMap<>();
        for (var part : ModelRig.segments(ORIGIN, Profiles.modelLayer(layer), frame, scale, gait, motion, aquatic))
            assertNull(segments.put(part.name(), part), part.name());
        assertFalse(segments.isEmpty(), layer);

        var renderPose = new PoseStack();
        // Keep the renderer's original operations here to test the equivalent common-side transform.
        renderPose.scale(scale, scale, scale);
        rotate.accept(renderPose);
        renderPose.scale(-1, -1, 1);
        renderPose.translate(0, -1.501f, 0);
        Map<String, Segment> unseen = new HashMap<>(segments);
        root.visit(renderPose, (pose, path, index, cube) -> {
            Segment part = unseen.remove(ModelRig.key(path, index));
            if (part == null) return;
            String label = layer + part.name();
            var matrix = pose.pose();
            var lo = new Vector3f(Float.POSITIVE_INFINITY);
            var hi = new Vector3f(Float.NEGATIVE_INFINITY);
            for (var face : cube.polygons) for (var vertex : face.vertices()) {
                var relative = matrix.transformPosition(vertex.worldX(), vertex.worldY(), vertex.worldZ(), new Vector3f());
                Vec3 local = part.toLocal(ORIGIN.add(relative.x, relative.y, relative.z));
                lo.min(new Vector3f((float)local.x, (float)local.y, (float)local.z));
                hi.max(new Vector3f((float)local.x, (float)local.y, (float)local.z));
            }
            checkSpan(lo.x, hi.x, part.half().x, label + " x");
            checkSpan(lo.y, hi.y, part.half().y, label + " y");
            checkSpan(lo.z, hi.z, part.half().z, label + " z");
            // A 180-degree turn may leave the box unchanged while making the corpse mesh face back.
            checkDirection(matrix.transformDirection(1, 0, 0, new Vector3f()), part.rotate(Vec3.X_AXIS), label);
            checkDirection(matrix.transformDirection(0, -1, 0, new Vector3f()), part.rotate(Vec3.Y_AXIS), label);
            checkDirection(matrix.transformDirection(0, 0, -1, new Vector3f()), part.rotate(Vec3.Z_AXIS), label);
        });
        assertTrue(unseen.isEmpty(), () -> layer + " missing vanilla cubes " + unseen.keySet());
        return segments;
    }

    private static void checkSpan(float min, float max, double half, String label) {
        assertEquals(0, (max + min) * .5, EPSILON, label + " center");
        // Flat wings and fins intentionally have a small collision thickness.
        assertTrue((max - min) * .5 <= half + EPSILON, label + " extent");
        if (max - min > .025f) assertEquals(half, (max - min) * .5, EPSILON, label + " extent");
    }

    private static void checkDirection(Vector3f model, Vec3 hitbox, String label) {
        model.normalize();
        assertEquals(model.x, hitbox.x, EPSILON, label);
        assertEquals(model.y, hitbox.y, EPSILON, label);
        assertEquals(model.z, hitbox.z, EPSILON, label);
    }
}
