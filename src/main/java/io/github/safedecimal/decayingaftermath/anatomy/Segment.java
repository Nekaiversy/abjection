package io.github.safedecimal.decayingaftermath.anatomy;

import io.github.safedecimal.decayingaftermath.medical.BodyPart;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;

/** An oriented box. Distances in blocks, local axes left, up and forward. Treat rotations as read-only. */
public record Segment(String name, BodyPart part, int parent, Vec3 center, Vec3 half, Quaternionf rotation, Slice slice) {
    /** Interval on the original cube from its top (0) to bottom (16), including repeat cuts. */
    public record Slice(int start,int end) {
        public static final Slice FULL=new Slice(0,16);
        public Slice {
            if (start<0 || start>=end || end>16) throw new IllegalArgumentException("Invalid limb interval");
        }
    }
    public Segment(String name,BodyPart part,int parent,Vec3 center,Vec3 half,Quaternionf rotation) {
        this(name,part,parent,center,half,rotation,Slice.FULL);
    }
    public Segment moved(Vec3 point, Quaternionf orientation) {
        return new Segment(name,part,parent,point,half,orientation,slice);
    }
    public Segment reparent(int index) {
        return new Segment(name,part,index,center,half,rotation,slice);
    }
    public Segment crop(int start,int end) {
        if (start<slice.start || end>slice.end) throw new IllegalArgumentException("Cut outside limb");
        if (slice.start==start && slice.end==end) return this;
        double unit=half.y/(slice.end-slice.start);
        Vec3 point=toWorld(new Vec3(0,(slice.start+slice.end-start-end)*unit,0));
        return new Segment(name,part,parent,point,new Vec3(half.x,(end-start)*unit,half.z),rotation,new Slice(start,end));
    }
    public Vec3 toWorld(Vec3 local) { return center.add(rotate(local)); }
    public Vec3 toLocal(Vec3 world) { return unrotate(world.subtract(center)); }
    public Vec3 rotate(Vec3 dir) { return transform(rotation, dir, 1); }
    public Vec3 unrotate(Vec3 dir) { return transform(rotation, dir, -1); }

    // Rotate only relative coordinates. Float world positions lose precision far from spawn.
    static Vec3 transform(Quaternionf q, Vec3 v, int sign) {
        double x = q.x, y = q.y, z = q.z, w = sign*q.w;
        double a = 2*(y*v.z-z*v.y), b = 2*(z*v.x-x*v.z), c = 2*(x*v.y-y*v.x);
        return new Vec3(v.x + w*a + y*c-z*b, v.y + w*b + z*a-x*c, v.z + w*c + x*b-y*a);
    }

    public double verticalExtent(Quaternionf q, double padding) {
        double x=q.x, y=q.y, z=q.z, w=q.w;
        return 2*Math.abs(x*y+z*w)*(half.x+padding) + Math.abs(1-2*(x*x+z*z))*(half.y+padding)
                + 2*Math.abs(y*z-x*w)*(half.z+padding);
    }

    public AABB bounds() {
        double x = rotation.x, y = rotation.y, z = rotation.z, w = rotation.w;
        double dx = Math.abs(1-2*(y*y+z*z))*half.x + 2*Math.abs(x*y-z*w)*half.y + 2*Math.abs(x*z+y*w)*half.z;
        double dy = verticalExtent(rotation,0);
        double dz = 2*Math.abs(x*z-y*w)*half.x + 2*Math.abs(y*z+x*w)*half.y + Math.abs(1-2*(x*x+y*y))*half.z;
        return AABB.ofSize(center, 2*dx, 2*dy, 2*dz);
    }

    public boolean contains(Vec3 world) {
        Vec3 p = toLocal(world);
        return Math.abs(p.x)<=half.x && Math.abs(p.y)<=half.y && Math.abs(p.z)<=half.z;
    }

    /** Slab intersection parameter on the finite ray. Starting inside counts as a contact at zero. */
    public double intersect(Vec3 from, Vec3 delta, double limit) {
        return intersect(from,delta,limit,0);
    }

    double intersect(Vec3 from,Vec3 delta,double limit,double padding) {
        Vec3 p = toLocal(from), d = unrotate(delta);
        double lo = 0, hi = limit;
        for (int i = 0; i < 3; i++) {
            double pos = component(p,i), step = component(d,i), radius = component(half,i)+padding;
            if (Math.abs(step) < 1e-10) {
                if (Math.abs(pos) > radius) return Double.POSITIVE_INFINITY;
                continue;
            }
            double a = (-radius-pos)/step, b = (radius-pos)/step;
            lo = Math.max(lo, Math.min(a,b));
            hi = Math.min(hi, Math.max(a,b));
            if (lo > hi) return Double.POSITIVE_INFINITY;
        }
        return lo;
    }

    private static double component(Vec3 v, int axis) { return axis==0 ? v.x : axis==1 ? v.y : v.z; }

    public Impact surface(Vec3 world) {
        Vec3 p = toLocal(world);
        double x = Math.clamp(p.x,-half.x,half.x), y = Math.clamp(p.y,-half.y,half.y), z = Math.clamp(p.z,-half.z,half.z);
        double dx = half.x-Math.abs(p.x), dy = half.y-Math.abs(p.y), dz = half.z-Math.abs(p.z);
        Vec3 normal;
        if (dx <= dy && dx <= dz) {
            x = Math.copySign(half.x,p.x);
            normal = new Vec3(Math.copySign(1,p.x),0,0);
        } else if (dy <= dz) {
            y = Math.copySign(half.y,p.y);
            normal = new Vec3(0,Math.copySign(1,p.y),0);
        } else {
            z = Math.copySign(half.z,p.z);
            normal = new Vec3(0,0,Math.copySign(1,p.z));
        }
        return new Impact(this,toWorld(new Vec3(x,y,z)),rotate(normal));
    }
}
