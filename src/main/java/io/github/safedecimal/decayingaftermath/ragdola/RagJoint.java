package io.github.safedecimal.decayingaftermath.ragdola;

import net.minecraft.world.phys.Vec3;
import org.joml.Quaterniond;
import org.joml.Vector3d;

/** An XPBD ball joint with anatomical angular limits in the parent frame. */
final class RagJoint {
    private final RagBone a, b;
    private final Vector3d localA, localB;
    private final Quaterniond restInverse;
    private final Limit limit;
    private final Vector3d ra = new Vector3d(), rb = new Vector3d(), n = new Vector3d();
    private final Vector3d ta = new Vector3d(), tb = new Vector3d(), lambda = new Vector3d();
    private final Quaterniond relative = new Quaterniond();

    private record Limit(double low, double high, double twist, double bend) {
        static Limit forBone(String name) {
            // In the shared rig +Z points forward. Elbows bend forward and knees bend back.
            if (name.endsWith("_lower_arm")) return new Limit(-2.45, .04, .13, .06);
            if (name.endsWith("_shin")) return new Limit(-.04, 2.40, .07, .05);
            if (name.endsWith("_foot")) return new Limit(-.42, .56, .2, .24);
            if (name.endsWith("_hand")) return new Limit(-.8, .72, .6, .35);
            if (name.endsWith("_thigh")) return new Limit(-1.9, .68, .55, .78);
            if (name.endsWith("_upper_arm")) return new Limit(-2.7, .95, 1.28, 1.85);
            if (RagAttachments.isHead(name)) return new Limit(-.6, .72, 1.12, .5);
            if (name.equals("upper_torso")) return new Limit(-.35, .65, .55, .3);
            return new Limit(-1.15, 1.15, .66, .9);
        }
    }

    RagJoint(RagBone parent, RagBone child, boolean r15) {
        a = parent;
        b = child;
        String name = RagAttachments.partName(b.source);
        String id = b.source.name();
        boolean folded = id.equals("/arms") || id.startsWith("/arms/");
        limit = folded ? new Limit(-.06,.20,.05,.045) : Limit.forBone(name);
        Vec3 h = b.source.half();
        // Limb anchors are calculated from the actual posed chain, preserving slim, baby and partial rigs.
        Vec3 joint;
        if (id.equals("/arms")) {
            // Both sleeves and the folded forearms share one pivot. Anchoring
            // the nearest point of just the first sleeve rolls the other one
            // across the face. Use the midpoint between the two shoulders.
            Vec3 shoulder = a.source.toLocal(b.source.toWorld(new Vec3(0, h.y * .5, 0)));
            joint = a.source.toWorld(new Vec3(0, shoulder.y, shoulder.z));
        } else if (r15 || id.endsWith("_leg") || id.endsWith("_arm") || id.startsWith("tentacle")) {
            double y = name.equals("upper_torso") || name.equals("head") ? -h.y : h.y;
            joint = b.source.toWorld(new Vec3(0, y, 0));
        } else {
            Vec3 v = b.source.toLocal(a.source.center());
            double furthest = Math.max(Math.abs(v.x / h.x), Math.max(Math.abs(v.y / h.y), Math.abs(v.z / h.z)));
            joint = b.source.toWorld(v.scale(1 / Math.max(1, furthest)));
        }
        localA = RagBone.vector(a.source.toLocal(joint));
        localB = RagBone.vector(b.source.toLocal(joint));
        restInverse = r15 ? new Quaterniond() : new Quaterniond(b.q).conjugate().mul(a.q);
    }

    void reset() { lambda.zero(); }

    void solve(double inverseDtSquared) {
        a.q.conjugate(relative).mul(b.q).mul(restInverse);
        // Shortest rotation vector, avoiding Euler singularities as the torso rolls over.
        double s = Math.sqrt(relative.x * relative.x + relative.y * relative.y + relative.z * relative.z);
        if (s > 1e-7) {
            double k = Math.copySign(2 * Math.atan2(s, Math.abs(relative.w)) / s, relative.w);
            double x = relative.x * k, y = relative.y * k, z = relative.z * k;
            n.set(x - Math.clamp(x, limit.low, limit.high), y - Math.clamp(y, -limit.twist, limit.twist),
                    z - Math.clamp(z, -limit.bend, limit.bend));
            if (n.lengthSquared() > 1e-10) {
                a.q.transform(n);
                double strength = .88 / (a.invInertia + b.invInertia);
                a.rotate(n, strength * a.invInertia);
                b.rotate(n, -strength * b.invInertia);
            }
        }

        a.q.transform(localA, ra);
        b.q.transform(localB, rb);
        n.set(b.p).sub(a.p).add(rb).sub(ra);
        double error = n.length();
        if (error < 1e-7) return;
        n.div(error);
        ra.cross(n, ta);
        rb.cross(n, tb);
        double w = a.invMass + b.invMass + a.invInertia * ta.lengthSquared() + b.invInertia * tb.lengthSquared();
        double alpha = .0006 * inverseDtSquared;
        double dl = (error - alpha * lambda.dot(n)) / (w + alpha);
        lambda.fma(dl, n);
        a.p.fma(dl * a.invMass, n);
        b.p.fma(-dl * b.invMass, n);
        a.rotate(ta, dl * a.invInertia);
        b.rotate(tb, -dl * b.invInertia);
    }
}
