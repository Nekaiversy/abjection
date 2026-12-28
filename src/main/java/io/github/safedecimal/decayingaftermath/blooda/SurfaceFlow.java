package io.github.safedecimal.decayingaftermath.blooda;

import io.github.safedecimal.decayingaftermath.anatomy.Segment;
import io.github.safedecimal.decayingaftermath.blooda.BloodDelta.Wound;
import io.github.safedecimal.decayingaftermath.medical.BodyPart;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;

/** Local contact points follow the skin when joints bend. Gravity is always in world space. */
final class SurfaceFlow {
    static final int LIFETIME = 230;
    private static final int MAX_BEADS = 10, MAX_SPOTS = 88;
    private static final Vec3 GRAVITY = new Vec3(0,-.009,0);
    private final ArrayList<Bead> beads = new ArrayList<>();
    private final ArrayDeque<Spot> spots = new ArrayDeque<>();
    private List<Spot> snapshot;
    private long updated;

    interface Detached { void drop(Vec3 point, Vec3 velocity, int rgb); }
    record Spot(String bone, BodyPart part, Direction face, Vec3 unit, float radius, int rgb, long time) {}
    private static final class Bead {
        String bone;
        Direction face;
        Vec3 unit, velocity;
        int rgb, age;
        float radius;

        Bead(Segment s, Wound w, long tick) {
            bone=s.name();
            face=w.face();
            unit=w.position();
            rgb=w.rgb();
            radius=.009f+Math.min(24,w.pressure())*.00062f;
            double jitter=Math.sin(tick*2.39+w.born())*.009;
            velocity=new Vec3(jitter,-.005,jitter*.61);
        }
    }

    List<Spot> snapshot() {
        if (snapshot==null) snapshot=List.copyOf(spots);
        return snapshot;
    }

    void start(Segment segment,Wound wound,long now) {
        if (beads.size()>=MAX_BEADS || wound.pressure()==0 || wound.dressing()>0) return;
        var bead=new Bead(segment,wound,now);
        beads.add(bead);
        mark(segment,bead,now);
    }

    private void mark(Segment s,Bead b,long now) {
        if (spots.size()>=MAX_SPOTS) spots.removeFirst();
        spots.addLast(new Spot(s.name(),s.part(),b.face,b.unit,b.radius,b.rgb,now));
        snapshot=null;
    }

    boolean stale(long now) { return now-updated>LIFETIME || beads.isEmpty() && spots.isEmpty(); }
    boolean moving() { return !beads.isEmpty(); }

    void tick(List<Segment> pose,long now,Detached fall) {
        updated=now;
        while (!spots.isEmpty() && now-spots.getFirst().time()>LIFETIME) {
            spots.removeFirst();
            snapshot=null;
        }
        for (int i=beads.size()-1;i>=0;i--) {
            Bead b=beads.get(i);
            Segment s=null;
            for (Segment candidate:pose) if (candidate.name().equals(b.bone)) {s=candidate;break;}
            if (s==null || ++b.age>65 || !advance(pose,s,b,now,fall)) beads.remove(i);
        }
    }

    private boolean advance(List<Segment> pose,Segment s,Bead b,long now,Detached fall) {
        Vec3 n=b.face.getUnitVec3(), h=s.half();
        Vec3 local=b.unit.multiply(h);
        Vec3 gravity=s.unrotate(GRAVITY);
        Vec3 v=b.velocity.scale(.74).add(gravity);
        v=v.subtract(n.scale(v.dot(n)));
        Vec3 next=local.add(v);
        Vec3 edge=new Vec3(Math.clamp(next.x,-h.x,h.x),Math.clamp(next.y,-h.y,h.y),Math.clamp(next.z,-h.z,h.z));
        Vec3 excess=next.subtract(edge);
        b.unit=unit(edge,h);
        b.velocity=v;
        boolean underside=gravity.dot(n)>.006;
        if (excess.lengthSqr()<1e-10 && !underside) {
            mark(s,b,now);
            return v.lengthSqr()>1e-6 || b.age<8;
        }
        Vec3 point=s.toWorld(edge);
        Vec3 velocity=s.rotate(v).add(0,-.012,0);
        // At wrists, shoulders and hips, prefer a touching lower segment to a free drop.
        Vec3 probe=point.add(velocity.normalize().scale(.026));
        double nearest=.029*.029;
        Segment receiver=null;
        for (var other:pose) {
            if (other==s || !other.bounds().inflate(.03).contains(probe)) continue;
            var contact=other.surface(probe);
            double d=probe.distanceToSqr(contact.point());
            if (d<nearest && contact.point().y<point.y-.002 && contact.normal().y>-.6) {
                receiver=other;
                nearest=d;
            }
        }
        if (receiver!=null) {
            var contact=receiver.surface(probe);
            b.bone=receiver.name();
            b.face=Direction.getApproximateNearest(receiver.unrotate(contact.normal()));
            b.unit=unit(receiver.toLocal(contact.point()),receiver.half());
            b.velocity=receiver.unrotate(velocity.scale(.65));
            mark(receiver,b,now);
            return true;
        }
        if (!underside && gravity.dot(n)<-.001 && excess.lengthSqr()>1e-10) {
            // A wet upper face wraps over its rim. A lower rim releases the bead.
            Direction side=Direction.getApproximateNearest(excess);
            if (s.rotate(side.getUnitVec3()).y>-.65) {
                b.face=side;
                b.velocity=n.scale(-v.length());
                mark(s,b,now);
                return true;
            }
        }
        fall.drop(point.add(s.rotate(n).scale(.018)),velocity,b.rgb);
        return false;
    }

    private static Vec3 unit(Vec3 v,Vec3 h) {
        return new Vec3(Math.clamp(v.x/h.x,-1,1),Math.clamp(v.y/h.y,-1,1),Math.clamp(v.z/h.z,-1,1));
    }
}
