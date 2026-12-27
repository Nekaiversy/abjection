package io.github.safedecimal.decayingaftermath.ragdola;

import io.github.safedecimal.decayingaftermath.anatomy.Segment;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaterniond;
import org.joml.Quaternionf;
import org.joml.Vector3d;

/** Mutable solver state. No mutable object from a published pose is retained as working storage. */
final class RagBone {
    final Segment source;
    RagBone parent;
    private record Attachment(RagBone owner, Vector3d offset, Quaterniond rotation) {}
    private Attachment attachment;
    private Vec3 contactHalf;
    final Vector3d p, velocity, previous = new Vector3d(), spin = new Vector3d();
    final Quaterniond q, previousQ = new Quaterniond();
    final Vector3d extent = new Vector3d(), previousExtent = new Vector3d();
    final Vector3d ax = new Vector3d(), ay = new Vector3d(), az = new Vector3d();
    final double invMass, invInertia, radius;
    double submerged;
    boolean grounded;
    private final Quaterniond change = new Quaterniond();
    private final Vector3d lever = new Vector3d(), torque = new Vector3d();

    RagBone(Segment segment, Vec3 initialVelocity) {
        source = segment;
        p = vector(segment.center());
        velocity = vector(initialVelocity);
        q = new Quaterniond(segment.rotation()).normalize();
        Vec3 h = segment.half();
        contactHalf = h;
        radius = Math.max(.015, Math.min(h.x, Math.min(h.y, h.z)));
        // Isotropic approximation to the inertia tensor of a box, bounded for very small bones.
        invMass = 1 / Math.clamp(8 * h.x * h.y * h.z, .012, 2.0);
        invInertia = invMass * 4.5 / Math.max(.04, h.lengthSqr());
        extents();
    }

    void attachTo(RagBone owner) {
        Quaterniond inverse = owner.q.conjugate(new Quaterniond());
        Vector3d offset = inverse.transform(p.sub(owner.p, new Vector3d()));
        attachment = new Attachment(owner, offset, inverse.mul(q).normalize());
    }

    RagBone owner() { return attachment == null ? this : attachment.owner; }

    void followOwner() {
        if (attachment == null) return;
        var owner = attachment.owner;
        owner.q.transform(attachment.offset, p).add(owner.p);
        q.set(owner.q).mul(attachment.rotation).normalize();
        extents();
    }

    static Vector3d vector(Vec3 v) { return new Vector3d(v.x, v.y, v.z); }

    static void cap(Vector3d value, double limit) {
        if (value.lengthSquared() > limit * limit) value.normalize(limit);
    }

    double kinetic() {
        return velocity.lengthSquared() / invMass + spin.lengthSquared() / invInertia;
    }

    Segment snapshot() {
        return new Segment(source.name(), source.part(), source.parent(), new Vec3(p.x, p.y, p.z),
                source.half(), new Quaternionf(q));
    }

    void savePose() {
        previous.set(p);
        previousQ.set(q);
        previousExtent.set(extent);
    }

    void begin(double dt) {
        savePose();
        grounded = false;
        // Damping and gravity are expressed in Minecraft ticks, independently of the substep count.
        velocity.y += (-.08 + .105 * submerged) * dt;
        velocity.mul(1 - (.02 + .34 * submerged) * dt);
        cap(velocity, 3.85);
        spin.mul(1 - (.065 + .35 * submerged) * dt);
        cap(spin, 1.15);
        p.fma(dt, velocity);
        q.integrate(dt, spin.x, spin.y, spin.z).normalize();
    }

    void finish(double dt) {
        if (!p.isFinite() || !q.isFinite()) {
            p.set(previous);
            q.set(previousQ);
            extents();
        }
        p.sub(previous, velocity).div(dt);
        previousQ.conjugate(change).premul(q);
        spin.set(change.x, change.y, change.z).mul(Math.copySign(2.0 / dt, change.w));
        if (grounded) {
            if (velocity.y < 0) velocity.y = 0;
            double speed = Math.sqrt(velocity.x * velocity.x + velocity.z * velocity.z);
            if (speed > 0) {
                double drag = Math.max(0, 1 - .055 * dt / speed);
                velocity.x *= drag;
                velocity.z *= drag;
            }
            spin.mul(1 - .6 * dt);
        }
    }

    // Clothing changes ground contact, not joint anchors, hit boxes, mass or skin scale.
    boolean fit(double padding) {
        Vec3 h = source.half();
        if (contactHalf.y == h.y + padding) return false;
        contactHalf = h.add(padding, padding, padding);
        extents();
        return true;
    }

    void extents() {
        Vec3 h = contactHalf;
        q.transformUnitPositiveX(ax).mul(h.x);
        q.transformUnitPositiveY(ay).mul(h.y);
        q.transformUnitPositiveZ(az).mul(h.z);
        extent.set(Math.abs(ax.x) + Math.abs(ay.x) + Math.abs(az.x),
                Math.abs(ax.y) + Math.abs(ay.y) + Math.abs(az.y),
                Math.abs(ax.z) + Math.abs(ay.z) + Math.abs(az.z));
    }

    /** First order rotation by a small world-space XPBD angular correction. */
    void rotate(Vector3d axis, double factor) {
        double scale = factor * .5;
        q.premul(axis.x * scale, axis.y * scale, axis.z * scale, 1).normalize();
    }

    /** Resolve the contact torque about the centre; flat contacts use the middle of the resting face. */
    void tilt(RagBone collider, double nx, double ny, double nz, double amount) {
        Vec3 h = collider.contactHalf;
        var x = collider.ax;
        var y = collider.ay;
        var z = collider.az;
        lever.set(collider.p).sub(p)
                .fma(-Math.clamp(x.dot(nx, ny, nz) / (.15 * h.x), -1, 1), x)
                .fma(-Math.clamp(y.dot(nx, ny, nz) / (.15 * h.y), -1, 1), y)
                .fma(-Math.clamp(z.dot(nx, ny, nz) / (.15 * h.z), -1, 1), z);
        lever.cross(nx, ny, nz, torque);
        double strength = Math.min(amount, .06) * invInertia / (invMass + invInertia * torque.lengthSquared());
        rotate(torque, strength);
        extents();
    }
}
