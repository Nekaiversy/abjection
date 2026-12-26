package io.github.safedecimal.decayingaftermath.ragdola;

import io.github.safedecimal.decayingaftermath.anatomy.Segment;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3d;

/** One server-owned articulated body. Units are blocks and game ticks, never frame time. */
public final class RagPhysics {
    private final RagBone[] bones;
    private final RagJoint[] joints;
    private final RagTerrain terrain = new RagTerrain();
    private final Vector3d offset = new Vector3d(), torque = new Vector3d();
    private AABB bounds;
    private List<Segment> pose;
    private int still;
    private long restingTerrain;
    private boolean asleep, landed;
    public boolean supported() { return landed || asleep; }
    private double impactSpeed;

    public RagPhysics(List<Segment> initial, Vec3 velocity) {
        if (initial.isEmpty()) throw new IllegalArgumentException("Missing skeleton");
        bones = new RagBone[initial.size()];
        boolean r15 = initial.getFirst().name().equals("lower_torso");
        List<RagJoint> links = new ArrayList<>();
        for (int i = 0; i < bones.length; i++) {
            Segment part = initial.get(i);
            RagBone bone = bones[i] = new RagBone(part, velocity);
            if (part.parent() >= 0) links.add(new RagJoint(bones[part.parent()], bone, r15));
        }
        joints = links.toArray(RagJoint[]::new);
        // Break unstable upright symmetry even when someone uses the command at rest.
        if (velocity.horizontalDistanceSqr() < .001 && bones.length > 1) {
            double floor = initial.getFirst().center().y;
            Vec3 heading = initial.getFirst().rotate(Vec3.Z_AXIS);
            for (RagBone b : bones) {
                double tilt = Math.clamp(b.p.y - floor, -.3, .85) * .083;
                b.velocity.add(heading.x * tilt, 0, heading.z * tilt);
            }
        }
        publish();
    }

    public List<Segment> segments() { return pose; }
    public boolean sleeping() { return asleep; }
    public AABB bounds() { return bounds; }
    /** Fastest ground contact since last consumption, in blocks per game tick. */
    public double takeImpactSpeed() {
        double hit = impactSpeed;
        impactSpeed = 0;
        return hit;
    }

    private void publish() {
        List<Segment> snapshot = new ArrayList<>(bones.length);
        AABB box = null;
        for (RagBone bone : bones) {
            var part = bone.snapshot();
            snapshot.add(part);
            box = box == null ? part.bounds() : box.minmax(part.bounds());
        }
        pose = List.copyOf(snapshot);
        bounds = box;
    }

    public void impulse(Vec3 worldPoint, Vec3 velocity) {
        if (!Double.isFinite(velocity.lengthSqr()) || velocity.lengthSqr() < 1e-10) return;
        int index = 0;
        double best = Double.POSITIVE_INFINITY;
        for (int i = 0; i < pose.size(); i++) {
            double distance = pose.get(i).bounds().distanceToSqr(worldPoint);
            if (distance < best) {
                best = distance;
                index = i;
            }
        }
        for (RagBone bone : bones) {
            double strength = bone == bones[index] ? 1 : .3;
            bone.velocity.add(strength * velocity.x, strength * velocity.y, strength * velocity.z);
            RagBone.cap(bone.velocity, 3.85);
        }
        var hit = bones[index];
        offset.set(worldPoint.x, worldPoint.y, worldPoint.z).sub(hit.p);
        offset.cross(velocity.x, velocity.y, velocity.z, torque);
        hit.spin.fma(hit.invInertia / hit.invMass, torque);
        RagBone.cap(hit.spin, 1.15);
        wake();
    }

    private void wake() {
        still = 0;
        asleep = false;
    }

    public void step(ServerLevel world, RagBody self, boolean reduced) {
        if (asleep) {
            if (restingTerrain == supports(world, self) && !fluidChanged(world)) return;
            wake();
        }
        AABB area = bounds;
        for (RagBone bone : bones) {
            bone.submerged = RagTerrain.water(world, bone);
            RagBone.cap(bone.velocity, 3.85);
            var v = bone.velocity;
            area = area.minmax(bounds.move(v.x, v.y, v.z));
        }
        area = area.inflate(.48);
        terrain.collect(world, area);
        var nearby = RagSpace.near(world, area);
        int passes = reduced ? 3 : 6;
        double dt = .5;
        boolean supported = false;
        double energy = 0;
        for (int step = 0; step < 2; step++) {
            for (RagBone b : bones) b.begin(dt);
            for (RagJoint joint : joints) joint.reset();
            for (int pass = 0; pass < passes; pass++) {
                for (int i = 0; i < joints.length; i++)
                    joints[(pass & 1) == 0 ? i : joints.length - 1 - i].solve(1 / (dt * dt));
                for (RagBone bone : bones) bone.extents();
                if (pass == 0 || pass == passes - 1) {
                    separateSelf();
                    separateBodies(self, nearby, reduced);
                }
                for (RagBone bone : bones) terrain.project(bone, pass < passes - 1);
            }
            for (RagBone b : bones) {
                if (b.grounded) impactSpeed = Math.max(impactSpeed, -b.velocity.y);
                b.finish(dt);
                supported |= b.grounded;
                energy += b.velocity.lengthSquared() + b.spin.lengthSquared() * .018;
            }
        }
        publish();
        landed = supported;
        if (!supported || energy > bones.length * .00034) still = 0;
        else if (++still >= 15) {
            asleep = true;
            restingTerrain = supports(world, self);
            for (RagBone b : bones) {
                b.velocity.zero();
                b.spin.zero();
            }
        }
    }

    private long supports(ServerLevel world, RagBody self) {
        var area = bounds.inflate(.075);
        terrain.collect(world, area);
        long signature = terrain.signature();
        for (var other : RagSpace.near(world, area)) {
            if (other != self && other.physics() != null)
                signature += 31L * other.id() + other.bounds().hashCode();
        }
        return signature;
    }

    private boolean fluidChanged(ServerLevel world) {
        for (RagBone b : bones)
            if (Math.abs(RagTerrain.water(world, b) - b.submerged) > .1) return true;
        return false;
    }

    /** Inscribed contact spheres keep disconnected limb chains apart without fighting the hinges. */
    private void separateSelf() {
        for (int i = 1; i < bones.length; i++) {
            var a = bones[i];
            for (int j = 0; j < i; j++) {
                if (a.source.parent() == j) continue;
                var b = bones[j];
                double distance = a.p.distanceSquared(b.p);
                double separation = a.radius + b.radius;
                if (distance >= separation * separation || distance < 1e-12) continue;
                double amount = (separation / Math.sqrt(distance) - 1) / (a.invMass + b.invMass);
                a.p.sub(b.p, offset);
                a.p.fma(amount * a.invMass, offset);
                b.p.fma(-amount * b.invMass, offset);
            }
        }
    }

    private void separateBodies(RagBody self, Collection<RagBody> nearby, boolean reduced) {
        int budget = reduced ? 4 : 12;
        for (RagBody other : nearby) {
            var physics = other.physics();
            if (other == self || physics == null || physics == this) continue;
            if (--budget < 0) break;
            for (RagBone a : bones) for (RagBone b : physics.bones) {
                double dy = a.extent.y + b.extent.y - Math.abs(a.p.y - b.p.y);
                if (dy <= 0) continue;
                double dx = a.extent.x + b.extent.x - Math.abs(a.p.x - b.p.x);
                if (dx <= 0) continue;
                double dz = a.extent.z + b.extent.z - Math.abs(a.p.z - b.p.z);
                if (dz <= 0) continue;
                double depth = Math.min(dx, Math.min(dy, dz));
                if (depth == dy) offset.set(0, Math.copySign(1, a.p.y - b.p.y), 0);
                else if (depth == dx) offset.set(Math.copySign(1, a.p.x - b.p.x), 0, 0);
                else offset.set(0, 0, Math.copySign(1, a.p.z - b.p.z));
                a.p.fma(Math.min(.08, depth) * (physics.asleep ? 1 : .6), offset);
                if (offset.y > 0) a.grounded = true;
                double closing = b.velocity.dot(offset) - a.velocity.dot(offset);
                if (closing > .05) {
                    double impulse = Math.min(.45, closing * .45);
                    b.velocity.fma(-impulse, offset);
                    a.velocity.fma(impulse, offset);
                    physics.wake();
                }
            }
        }
    }
}
