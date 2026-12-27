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
    private final RagBone[] colliders, bones, attachments;
    private final RagJoint[] joints;
    private final RagBone head;
    private final boolean foldedArms;
    private final double mass;
    private int uprightTicks, tippingTicks;
    private double tipX, tipZ;
    private Vector3d rollAxis;
    private final Vector3d torsoUp = new Vector3d();
    private int rollSteps;
    private final RagTerrain terrain = new RagTerrain();
    private final Vector3d offset = new Vector3d(), torque = new Vector3d();
    private AABB bounds;
    private List<Segment> pose;
    private int still;
    private long restingTerrain;
    private boolean asleep, landed;
    private double spawnFeetY = Double.NaN, contactMargin;
    public boolean supported() { return landed || asleep; }
    private double impactSpeed;

    public RagPhysics(List<Segment> initial, Vec3 velocity) {
        this(initial,velocity,1);
    }

    RagPhysics(List<Segment> initial, Vec3 velocity, double mass) {
        this.mass=mass;
        if (initial.isEmpty()) throw new IllegalArgumentException("Missing skeleton");
        colliders = new RagBone[initial.size()];
        for (int i = 0; i < colliders.length; i++) colliders[i] = new RagBone(initial.get(i), velocity);
        int[] owners = RagAttachments.owners(initial);
        List<RagBone> moving = new ArrayList<>(), fixed = new ArrayList<>();
        for (int i = 0; i < colliders.length; i++) {
            RagBone collider = colliders[i];
            if (owners[i] == i) moving.add(collider);
            else {
                collider.attachTo(colliders[owners[i]]);
                fixed.add(collider);
            }
        }
        bones = moving.toArray(RagBone[]::new);
        attachments = fixed.toArray(RagBone[]::new);
        boolean r15 = initial.getFirst().name().equals("lower_torso");
        // Villagers, traders and witches share a crossed-arms pivot. The baby
        // model has the same pivot but its cubes live on child nodes.
        foldedArms = initial.stream().anyMatch(s -> boneName(s).equals("arms") || s.name().startsWith("/arms/"))
                && initial.stream().noneMatch(s -> boneName(s).equals("left_arm") || boneName(s).equals("right_arm"));
        boolean biped = r15 || initial.stream().anyMatch(s -> boneName(s).equals("left_leg") || boneName(s).equals("right_leg"))
                && (foldedArms || initial.stream().anyMatch(s -> boneName(s).equals("left_arm") || boneName(s).equals("right_arm")));
        RagBone skull = null;
        List<RagJoint> links = new ArrayList<>();
        for (RagBone bone : bones) {
            Segment part = bone.source;
            if (biped && boneName(part).equals("head")) skull = bone;
            if (part.parent() >= 0) {
                bone.parent = colliders[part.parent()].owner();
                links.add(new RagJoint(bone.parent, bone, r15));
            }
        }
        // A headless R15 still has a spine that can tip off the pelvis.
        head = skull == null && r15 && bones.length > 1 && bones[1].source.name().equals("upper_torso")
                ? bones[1] : skull;
        joints = links.toArray(RagJoint[]::new);
        // Break unstable upright symmetry even when someone uses the command at rest.
        if (velocity.horizontalDistanceSqr() < .001 && bones.length > 1) {
            double floor = initial.getFirst().center().y;
            Vec3 heading = initial.getFirst().rotate(Vec3.Z_AXIS);
            if (head != null) heading = heading.add(initial.getFirst().rotate(Vec3.X_AXIS).scale(.42)).normalize();
            for (RagBone b : bones) {
                double tilt = Math.clamp(b.p.y - floor, -.3, .85) * .083;
                b.velocity.add(heading.x * tilt, 0, heading.z * tilt);
            }
        }
        publish();
    }

    private static String boneName(Segment part) {
        return RagAttachments.partName(part);
    }

    public List<Segment> segments() { return pose; }
    void placeAt(double feetY) { spawnFeetY = feetY; }
    void fit(double[] padding) {
        double largest = 0;
        for (int i = 0; i < colliders.length; i++) {
            largest = Math.max(largest, padding[i]);
            if (colliders[i].fit(padding[i])) wake();
        }
        // The published hit boxes omit equipment. Its projected thickness is largest on a diagonal.
        contactMargin = Math.sqrt(3) * largest;
    }
    public boolean sleeping() { return asleep; }
    public AABB bounds() { return bounds; }
    /** Fastest ground contact since last consumption, in blocks per game tick. */
    public double takeImpactSpeed() {
        double hit = impactSpeed;
        impactSpeed = 0;
        return hit;
    }

    private void publish() {
        List<Segment> snapshot = new ArrayList<>(colliders.length);
        AABB box = null;
        for (RagBone collider : colliders) {
            collider.followOwner();
            var part = collider.snapshot();
            snapshot.add(part);
            box = box == null ? part.bounds() : box.minmax(part.bounds());
        }
        pose = List.copyOf(snapshot);
        bounds = box;
    }

    public void impulse(Vec3 worldPoint, Vec3 velocity) {
        impulse(worldPoint, velocity, .3, 1.15);
    }

    /** Pull the contacted body part toward a server-selected point with capped acceleration. */
    void drag(int index, Vec3 local, Vec3 target) {
        var bone=colliders[index].owner();
        Vec3 point=pose.get(index).toWorld(local);
        Vec3 arm=point.add(-bone.p.x, -bone.p.y, -bone.p.z);
        Vec3 speed=new Vec3(bone.velocity.x,bone.velocity.y,bone.velocity.z)
                .add(new Vec3(bone.spin.x,bone.spin.y,bone.spin.z).cross(arm));
        Vec3 pull=target.subtract(point).scale(.22).subtract(speed.scale(.38)).add(0,.065,0);
        double length=pull.length();
        if(length>.25)pull=pull.scale(.25/length);
        applyImpulse(index,point,pull,.18,.13);
    }

    /** A strike moves the contacted limb locally. The joints transfer most of the reaction. */
    void strike(Vec3 point, Vec3 direction, double speed) {
        Vec3 push = direction.normalize().scale(Math.min(.16, speed));
        impulse(point, new Vec3(push.x, Math.clamp(push.y, -.035, .025), push.z), .14, .25);
    }

    private void impulse(Vec3 worldPoint, Vec3 velocity, double transfer, double maxTurn) {
        if (!Double.isFinite(velocity.lengthSqr()) || velocity.lengthSqr() < 1e-10) return;
        int index = 0;
        double best = Double.POSITIVE_INFINITY;
        for (int i = 0; i < pose.size(); i++) {
            // A rotated limb can overlap the torso's AABB without touching the torso itself.
            Segment part = pose.get(i);
            Vec3 local = part.toLocal(worldPoint), h = part.half();
            double dx = Math.max(0, Math.abs(local.x) - h.x);
            double dy = Math.max(0, Math.abs(local.y) - h.y);
            double dz = Math.max(0, Math.abs(local.z) - h.z);
            double distance = dx*dx + dy*dy + dz*dz;
            if (distance < best) {
                best = distance;
                index = i;
            }
        }
        applyImpulse(index,worldPoint,velocity,transfer,maxTurn);
    }

    private void applyImpulse(int index,Vec3 worldPoint,Vec3 velocity,double transfer,double maxTurn) {
        velocity=velocity.scale(1/mass);
        var hit = colliders[index].owner();
        for (RagBone bone : bones) {
            double strength = bone == hit ? 1 : transfer;
            bone.velocity.add(strength * velocity.x, strength * velocity.y, strength * velocity.z);
            RagBone.cap(bone.velocity, 3.85);
        }
        offset.set(worldPoint.x, worldPoint.y, worldPoint.z).sub(hit.p);
        offset.cross(velocity.x, velocity.y, velocity.z, torque);
        torque.mul(hit.invInertia / hit.invMass);
        RagBone.cap(torque, maxTurn);
        hit.spin.add(torque);
        RagBone.cap(hit.spin, 1.15);
        wake();
    }

    /** Start a bounded fall on contact. A long robe and two flat feet can otherwise
     * keep a villager balanced indefinitely, even with a limp neck. */
    void collapseMob(Vec3 origin, int seed) {
        if (!foldedArms || head == null) {
            collapseQuadruped(origin, seed);
            return;
        }
        var body = bones[0];
        if (body.source.rotate(Vec3.Y_AXIS).y < .65 || head.p.y <= body.p.y) return;
        var away = origin == null ? Vec3.ZERO : body.source.center().subtract(origin);
        var direction = new Vec3(body.velocity.x, 0, body.velocity.z);
        if (direction.horizontalDistanceSqr() < .001) direction = new Vec3(away.x, 0, away.z);
        if (direction.horizontalDistanceSqr() < .001) direction = body.source.rotate(Vec3.Z_AXIS).scale(-1);
        // Angular velocity about up x direction takes the head away from the blow.
        startRoll(new Vector3d(direction.z, 0, -direction.x).normalize());
    }

    /** Four planted feet are a stable base even after death. Roll away from the killing
     * blow, using a stable per-animal side for a head-on hit or a death without a source. */
    void collapseQuadruped(Vec3 origin, int seed) {
        var body = bones[0];
        if (!boneName(body.source).equals("body")) return;
        int legs = 0;
        for (var bone : bones) {
            String name = boneName(bone.source);
            if (bone.parent == body && (name.endsWith("_front_leg") || name.endsWith("_hind_leg"))) legs++;
        }
        if (legs != 4) return;
        var left = body.source.rotate(Vec3.X_AXIS);
        double side = origin == null ? 0 : left.dot(body.source.center().subtract(origin));
        double lateral = body.velocity.x * left.x + body.velocity.z * left.z;
        if (Math.abs(lateral) > .025) side = lateral;
        else if (Math.abs(side) < .025) side = (seed & 1) == 0 ? 1 : -1;
        // +Z rotation takes the top of the torso towards -X in the model frame.
        if (Math.hypot(left.x, left.z) < .5) return;
        startRoll(new Vector3d(-left.z, 0, left.x).normalize().mul(-Math.signum(side)));
    }

    private void startRoll(Vector3d axis) {
        rollAxis = axis;
        // In native quadruped models the torso cube is baked on its side. Track the
        // body's starting world up in its own frame, regardless of the cube's axes.
        torsoUp.set(0, 1, 0);
        bones[0].q.transformInverse(torsoUp);
        rollSteps = 24;
    }

    private void rollOnContact() {
        if (rollAxis == null) return;
        var body = bones[0];
        double upright = body.q.transform(torsoUp, torque).y;
        if (body.submerged > .2 || upright < .24 || rollSteps == 0) {
            rollAxis = null;
            return;
        }
        if (!landed) return;
        rollSteps--;
        // Ramp up over the first contacts and let gravity finish the roll. Stop after
        // 12 ticks even against a wall. Waking the corpse never restarts this impulse.
        double target = .30 * Math.min(1, upright / .55);
        double turn = Math.clamp(target - body.spin.dot(rollAxis), 0, .16);
        if (turn == 0) return;
        // Distribute the angular impulse about the centre of mass. The feet can slip
        // and fold at their joints without adding any net linear kick to the animal.
        double mass = 0;
        offset.zero();
        for (var bone : bones) {
            mass += 1 / bone.invMass;
            offset.fma(1 / bone.invMass, bone.p);
        }
        offset.div(mass);
        for (var bone : bones) {
            bone.p.sub(offset, torque);
            torque.cross(rollAxis);
            bone.velocity.fma(-turn, torque);
            bone.spin.fma(turn, rollAxis);
        }
    }

    private void wake() {
        still = 0;
        uprightTicks = tippingTicks = 0;
        asleep = false;
    }

    /** A passive spine should sag off the support of the pelvis even in a symmetric seated pose.
     * Apply an equal and opposite pair of impulses. Stop trying when wedged against terrain. */
    private boolean tipIfUpright(double energy) {
        if (head == null || !landed || head.submerged > .2) return false;
        var hip = bones[0];
        head.p.sub(hip.p, offset);
        if (offset.y <= .48 * offset.length()) {
            uprightTicks = tippingTicks = 0;
            return false;
        }
        if (tippingTicks >= 36) return false;
        if (energy > bones.length * .004 && tippingTicks == 0) {
            uprightTicks = 0;
            return false;
        }
        if (++uprightTicks < 4) return true;
        if (tippingTicks == 0 || tippingTicks == 18) {
            // A seated body can brace itself on both arms. If a sideways fall stalls, roll
            // over the shorter back edge of the pelvis, away from the knees.
            var axis = tippingTicks == 0 ? hip.ax : hip.az;
            double side = tippingTicks == 0 ? Math.copySign(1, axis.x*offset.x + axis.z*offset.z) : -1;
            double length = Math.hypot(axis.x,axis.z);
            tipX = length > .01 ? side*axis.x/length : 1;
            tipZ = length > .01 ? side*axis.z/length : 0;
        }
        tippingTicks++;
        double speed = (head.velocity.x-hip.velocity.x)*tipX + (head.velocity.z-hip.velocity.z)*tipZ;
        double push = Math.clamp(.14-speed,0,.055) / (head.invMass+hip.invMass);
        offset.set(tipX,0,tipZ);
        head.velocity.fma(push*head.invMass,offset);
        hip.velocity.fma(-push*hip.invMass,offset);
        if (tippingTicks > 18) {
            // Overcome the stable flat face without accelerating a fall already in progress.
            double roll = hip.spin.x*tipZ - hip.spin.z*tipX;
            double turn = Math.clamp(.09-roll, 0, .045);
            hip.spin.add(turn*tipZ, 0, -turn*tipX);
        }
        return true;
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
        area = area.inflate(.48 + contactMargin);
        terrain.collect(world, area);
        if (Double.isFinite(spawnFeetY)) {
            for (RagBone collider : colliders) terrain.seat(collider, spawnFeetY);
            spawnFeetY = Double.NaN;
        }
        var nearby = RagSpace.near(world, area);
        double energy = solve(terrain, self, nearby, reduced);
        if (tipIfUpright(energy) || !landed || energy > bones.length * .00034) still = 0;
        else if (++still >= 15) {
            asleep = true;
            restingTerrain = supports(world, self);
            for (RagBone b : bones) {
                b.velocity.zero();
                b.spin.zero();
            }
        }
    }

    /** Advance the articulated body against this tick's collected collision geometry. */
    double solve(RagTerrain contacts, RagBody self, Collection<RagBody> nearby, boolean reduced) {
        int passes = reduced ? 3 : 6;
        double dt = .5;
        boolean supported = false;
        double energy = 0;
        for (int step = 0; step < 2; step++) {
            rollOnContact();
            for (RagBone collider : attachments) {
                collider.followOwner();
                collider.savePose();
            }
            double predicted = 0;
            for (RagBone b : bones) {
                b.begin(dt);
                predicted += b.kinetic();
            }
            for (RagJoint joint : joints) joint.reset();
            for (int pass = 0; pass < passes; pass++) {
                for (int i = 0; i < joints.length; i++)
                    joints[(pass & 1) == 0 ? i : joints.length - 1 - i].solve(1 / (dt * dt));
                for (RagBone bone : bones) bone.extents();
                if (pass == 0 || pass == passes - 1) {
                    separateSelf();
                    separateBodies(self, nearby, reduced);
                }
                for (RagBone collider : colliders) contacts.project(collider, pass < passes - 1);
            }
            double resolved = 0;
            for (RagBone b : bones) {
                if (b.grounded) impactSpeed = Math.max(impactSpeed, -b.velocity.y);
                b.finish(dt);
                supported |= b.grounded;
                resolved += b.kinetic();
            }
            // Depenetration moves positions. Don't let it turn a small push into a launch.
            // Limit the entire body so joints can still transfer motion between limbs.
            double scale = resolved > predicted ? Math.sqrt(predicted / resolved) : 1;
            for (RagBone b : bones) {
                if (scale < 1) {
                    b.velocity.mul(scale);
                    b.spin.mul(scale);
                }
                energy += b.velocity.lengthSquared() + b.spin.lengthSquared() * .018;
            }
        }
        publish();
        landed = supported;
        return energy;
    }

    private long supports(ServerLevel world, RagBody self) {
        var area = bounds.inflate(.075 + contactMargin);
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
                var b = bones[j];
                if (a.parent == b || b.parent == a) continue;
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
