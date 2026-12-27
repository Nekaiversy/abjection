package io.github.safedecimal.decayingaftermath.anatomy;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import io.github.safedecimal.decayingaftermath.medical.BodyPart;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.SharedConstants;
import net.minecraft.client.model.animal.cow.CowModel;
import net.minecraft.client.model.geom.LayerDefinitions;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.monster.warden.WardenModel;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.entity.state.WardenRenderState;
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

    @Test void allayAndArmadilloBindPosesUseTheSameWorldAxes() {
        var state = new LivingEntityRenderState();
        compareToVanilla("ALLAY", layers.get(ModelLayers.ALLAY).bakeRoot(),
                152, 1, ModelRig.Gait.GENERIC, state);
        compareToVanilla("ARMADILLO", layers.get(ModelLayers.ARMADILLO).bakeRoot(),
                -91, 1, ModelRig.Gait.GENERIC, state);
    }

    private static Map<String, Segment> compareToVanilla(String layer, ModelPart root, float yaw, float scale,
                                                          ModelRig.Gait gait, LivingEntityRenderState state) {
        var motion = new ModelRig.Motion(state.yRot * Mth.DEG_TO_RAD, state.xRot * Mth.DEG_TO_RAD, 0,
                state.walkAnimationPos, state.walkAnimationSpeed, state.ageInTicks);
        var frame = new Quaternionf().rotationY(-yaw * Mth.DEG_TO_RAD);
        Map<String, Segment> segments = new HashMap<>();
        for (var part : ModelRig.segments(ORIGIN, Profiles.modelLayer(layer), frame, scale, gait, motion))
            assertNull(segments.put(part.name(), part), part.name());
        assertFalse(segments.isEmpty(), layer);

        var renderPose = new PoseStack();
        // Keep the renderer's original operations here to test the equivalent common-side transform.
        renderPose.scale(scale, scale, scale);
        renderPose.rotate(Axis.YP.rotationDegrees(180 - yaw));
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
