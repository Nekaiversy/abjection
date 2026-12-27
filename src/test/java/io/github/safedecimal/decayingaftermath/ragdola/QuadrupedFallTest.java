package io.github.safedecimal.decayingaftermath.ragdola;

import io.github.safedecimal.decayingaftermath.anatomy.Segment;
import io.github.safedecimal.decayingaftermath.medical.BodyPart;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import static io.github.safedecimal.decayingaftermath.medical.BodyPart.*;
import static org.junit.jupiter.api.Assertions.*;

class QuadrupedFallTest {
    @BeforeAll static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    private static Segment box(Quaternionf q, String name, BodyPart part, double x, double y, double z,
                               double width, double height, double depth) {
        Vec3 centre = new Vec3(x,y,z).scale(1./16).yRot(q.angle()).add(0,.001,0);
        return new Segment(name,part,name.equals("body") ? -1 : 0,centre,
                new Vec3(width,height,depth).scale(1./32),q);
    }

    // VanillaQuadruped.pig in model pixels, including the distinct piglet proportions.
    private static List<Segment> pig(boolean baby, float yaw) {
        var q = new Quaternionf().rotationY(yaw);
        var rig = new ArrayList<Segment>();
        rig.add(baby ? box(q,"body",TORSO,0,5,-.5,7,6,9) : box(q,"body",TORSO,0,10,0,10,8,16));
        rig.add(baby ? box(q,"head",HEAD,0,7,4.495,7.05,6.05,7.04) : box(q,"head",HEAD,0,12,10.5,8,8,9));
        for (int sign : new int[]{-1,1}) {
            String side = sign > 0 ? "left_" : "right_";
            double x = sign * (baby ? 2.5 : 3), width = baby ? 2 : 4, height = baby ? 2 : 6;
            rig.add(box(q,side+"hind_leg",sign>0 ? LEFT_LEG : RIGHT_LEG,
                    x,height/2,baby ? -4 : -7,width,height,width));
            rig.add(box(q,side+"front_leg",sign>0 ? LEFT_ARM : RIGHT_ARM,
                    x,height/2,baby ? 3 : 5,width,height,width));
        }
        return rig;
    }

    private static RagTerrain floor() {
        var floor = new RagTerrain();
        floor.addBox(new AABB(-8,-1,-8,8,0,8));
        return floor;
    }

    @Test void pigsFallQuicklyAndStayDownOnFlatGround() {
        for (boolean baby : new boolean[]{false,true}) for (boolean reduced : new boolean[]{false,true}) {
            var body = new RagPhysics(pig(baby,0), Vec3.ZERO);
            body.collapseQuadruped(null, baby ? 1 : 0);
            checkFall(body,reduced,baby ? -1 : 1);
        }
    }

    @Test void sidewaysHitChoosesTheSideInTheAnimalsFrame() {
        var rig = pig(false,(float)(Math.PI / 2));
        var left = rig.getFirst().rotate(Vec3.X_AXIS);
        for (int side : new int[]{-1,1}) {
            var body = new RagPhysics(rig,Vec3.ZERO);
            body.collapseQuadruped(left.scale(-2 * side),side > 0 ? 1 : 0);
            checkFall(body,false,side);
        }
    }

    @Test void rollStartsEvenWhenTheNativeTorsoCubeIsBakedSideways() {
        var rig = pig(false, .6f);
        var torso = rig.getFirst();
        var h = torso.half();
        rig.set(0, new Segment("/body", TORSO, -1, torso.center(), new Vec3(h.x, h.z, h.y),
                new Quaternionf(torso.rotation()).rotateX((float)Math.PI / 2)));
        var body = new RagPhysics(rig, Vec3.ZERO);
        body.collapseQuadruped(null, 0);
        var terrain = floor();
        var start = body.segments().getFirst();
        var left = start.rotate(Vec3.X_AXIS);
        var up = start.unrotate(Vec3.Y_AXIS);
        double roll = 0;
        for (int tick = 0; tick < 30; tick++) {
            body.solve(terrain, null, List.of(), false);
            roll = Math.max(roll, body.segments().getFirst().rotate(up).dot(left));
        }
        assertTrue(roll > .65, "Expected a sideways fall, roll=" + roll);
    }

    private static void checkFall(RagPhysics body, boolean reduced, int side) {
        var terrain = floor();
        var initial = body.segments().getFirst();
        var left = initial.rotate(Vec3.X_AXIS);
        for (int tick = 1; tick <= 60; tick++) {
            body.solve(terrain,null,List.of(),reduced);
            var torso = body.segments().getFirst();
            assertTrue(body.bounds().minY >= -1e-5, "floor penetration at " + tick);
            assertTrue(torso.center().y < initial.center().y + .25, "launched at " + tick);
            double roll = side * torso.rotate(new Vec3(0,1,0)).dot(left);
            if (tick == 12 || tick == 60) {
                assertTrue(roll > .75, "Expected a sideways fall at " + tick + ", roll=" + roll
                        + ", reduced=" + reduced + ", half=" + initial.half() + ", pose=" + torso);
                assertTrue(torso.center().y < initial.center().y, "torso still at standing height");
            }
        }
    }

    @Test void noArtificialRollWhileAirborne() {
        var terrain = new RagTerrain();
        var rig = pig(false,0);
        var falling = new RagPhysics(rig,Vec3.ZERO);
        var control = new RagPhysics(rig,Vec3.ZERO);
        falling.collapseQuadruped(null,0);
        for (int i=0; i<8; i++) {
            falling.solve(terrain,null,List.of(),false);
            control.solve(terrain,null,List.of(),false);
        }
        assertEquals(control.segments(),falling.segments());
    }
}
