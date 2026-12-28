package io.github.safedecimal.decayingaftermath.ragdola;

import io.github.safedecimal.decayingaftermath.anatomy.Anatomy;
import io.github.safedecimal.decayingaftermath.anatomy.Segment;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.SharedConstants;
import net.minecraft.resources.Identifier;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static io.github.safedecimal.decayingaftermath.medical.BodyPart.*;
import static org.junit.jupiter.api.Assertions.*;

class RagAttachmentsTest {
    @BeforeAll static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    private static List<Segment> rig(Vec3 origin, Quaternionf rotation) {
        var head = new Segment("/head#2", HEAD, 0, origin, new Vec3(.24, .23, .24), rotation);
        var muzzle = new Segment("/head", HEAD, 1, head.toWorld(new Vec3(0, -.06, .31)),
                new Vec3(.13, .10, .09), rotation);
        var jaw = new Segment("/head/mouth/jaw", HEAD, 2, head.toWorld(new Vec3(0, -.17, .36)),
                new Vec3(.09, .05, .055), new Quaternionf(rotation).rotateX(.2f));
        var torso = new Segment("/body", TORSO, -1, head.toWorld(new Vec3(0, -.14, -.48)),
                new Vec3(.29, .31, .34), rotation);
        return List.of(torso, head, muzzle, jaw);
    }

    @Test void muzzleHitBoxesStayOnTheHeadWhenStruckAndDragged() {
        var bind = rig(new Vec3(0, 2, 0), new Quaternionf().rotateY(.74f).rotateX(.18f));
        var physics = new RagPhysics(bind, Vec3.ZERO);
        var terrain = new RagTerrain();
        terrain.addBox(new AABB(-8, -1, -8, 8, 0, 8));
        var muzzle = physics.segments().get(2);
        var hit = Anatomy.clip(physics.segments(), muzzle.toWorld(new Vec3(0, .04, .3)),
                muzzle.toWorld(new Vec3(0, .04, .03)));
        assertNotNull(hit);
        assertSame(muzzle, hit.segment());

        physics.strike(hit.point(), Vec3.X_AXIS, .15);
        var jaw = physics.segments().get(3);
        physics.drag(3, new Vec3(0, 0, .04), jaw.center().add(.3, .2, .4));
        for (int i = 0; i < 30; i++) {
            physics.solve(terrain, null, List.of(), i % 2 == 0);
            var pose = physics.segments();
            assertEquals(bind.size(), pose.size());
            assertRigid(bind, pose, 2);
            assertRigid(bind, pose, 3);
        }
    }

    @Test void contactOnTheMouthMovesTheHeadAndKeepsTheMouthAboveTheFloor() {
        var bind = rig(Vec3.ZERO, new Quaternionf().rotateX((float)Math.PI / 2));
        var head = new RagBone(bind.get(1), Vec3.ZERO);
        var muzzle = new RagBone(bind.get(2), Vec3.ZERO);
        muzzle.attachTo(head);
        head.p.y = .45;
        muzzle.followOwner();
        head.savePose();
        muzzle.savePose();
        head.p.y -= .13;
        var terrain = new RagTerrain();
        terrain.addBox(new AABB(-2, -1, -2, 2, 0, 2));
        terrain.project(head, false);
        assertFalse(head.grounded);
        terrain.project(muzzle, false);
        assertTrue(head.grounded);
        assertTrue(muzzle.snapshot().bounds().minY >= 0);
        var pose = List.of(bind.getFirst(), head.snapshot(), muzzle.snapshot(), bind.get(3));
        assertRigid(bind, pose, 2);
    }

    @Test void renderInterpolationKeepsTheMouthRigidWhileTheHeadTurns() {
        var before = rig(new Vec3(4, 2, 3), new Quaternionf());
        var after = rig(new Vec3(5, 3, 4), new Quaternionf().rotateY(2.1f).rotateX(.4f));
        var look = new RagBody.Appearance(new UUID(0, 1), 1, Identifier.fromNamespaceAndPath("minecraft", "pig"),
                true, false, 0, List.of(), Map.of(), List.of());
        var client = new RagBody(1, look, null, 100, 200);
        client.receive(before, 100, 100);
        client.receive(after, 101, 101);
        var pose = client.renderPose(102, 0);
        assertEquals(before.get(1).center().lerp(after.get(1).center(), .5), pose.get(1).center());
        assertRigid(before, pose, 2);
        assertRigid(before, pose, 3);
    }

    private static void assertRigid(List<Segment> bind, List<Segment> pose, int index) {
        Segment head0 = bind.get(1), head = pose.get(1), part0 = bind.get(index), part = pose.get(index);
        assertEquals(part0.name(), part.name());
        assertEquals(part0.parent(), part.parent());
        assertEquals(part0.half(), part.half());
        assertTrue(head0.toLocal(part0.center()).distanceTo(head.toLocal(part.center())) < 2e-6, part.name());
        for (Vec3 axis : List.of(Vec3.X_AXIS, Vec3.Y_AXIS, Vec3.Z_AXIS))
            assertTrue(head0.unrotate(part0.rotate(axis)).distanceTo(head.unrotate(part.rotate(axis))) < 2e-6,
                    part.name());
    }
}
