package io.github.safedecimal.decayingaftermath.anatomy;

import io.github.safedecimal.decayingaftermath.medical.BodyPart;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import static io.github.safedecimal.decayingaftermath.medical.BodyPart.*;

/** Common conversion for the animated model and the dedicated server. No client class references. */
public final class ModelRig {
    private ModelRig() {}

    /** Build collision boxes from the vanilla model layer metadata baked during resource processing. */
    public static List<Segment> segments(Vec3 origin, List<Profiles.ModelPart> source, Quaternionf frame,
                                         Quaternionf gaze, float stride, float phase) {
        Map<String,Matrix4f> transforms=new HashMap<>();
        List<Box> boxes=new ArrayList<>();
        for(var part:source) {
            float[] p=part.pose();
            String path=part.path();
            String parent=path.isEmpty()?null:path.substring(0,path.lastIndexOf('/')<0?0:path.lastIndexOf('/'));
            Matrix4f root=new Matrix4f().rotation(frame);
            Matrix4f base=path.isEmpty()?root:new Matrix4f(transforms.getOrDefault(parent,root));
            Matrix4f transform=base.translate(p[0]/16,p[1]/16,p[2]/16)
                    .rotateZYX(p[5],p[4],p[3]).scale(p[6],p[7],p[8]);
            String leaf=leaf(path);
            if(leaf.contains("head")||leaf.equals("skull")) {
                transform.rotateZYX(gaze.z(),gaze.y(),gaze.x());
            } else if(leaf.contains("leg")||leaf.contains("arm")||leaf.contains("wing")||leaf.contains("tail")) {
                float swing=stride*(leaf.contains("hind")||leaf.contains("right")?-1:1);
                transform.rotateX(swing*.62f+(float)Math.sin(phase)*.035f);
            }
            transforms.put(path,transform);
            for(int i=0;i<part.boxes().size();i++) {
                float[] b=part.boxes().get(i);
                boxes.add(new Box(path,i,new Matrix4f(transform),new Vec3(b[0]/16,b[1]/16,b[2]/16),
                        new Vec3(b[3]/16,b[4]/16,b[5]/16)));
            }
        }
        return ModelRig.segments(origin,boxes);
    }

    /** Native cube coordinates in blocks. The matrix is relative to the entity, never the world. */
    public record Box(String path, int index, Matrix4f transform, Vec3 min, Vec3 max) {
        public String name() { return key(path,index); }
        public Vec3 size() { return max.subtract(min); }
        public Vec3 center() { return min.lerp(max,.5); }
        double volume() {
            var d = size();
            return d.x*d.y*d.z;
        }
        public boolean cosmetic() {
            if (volume()>0) return false;
            // A transparent sheet of pixels is not the skull, ribcage or torso. A wing or
            // fin made entirely out of a sheet still has its own narrow contact surface.
            return !(path.contains("wing") || path.contains("fin") || path.contains("tail")
                    || path.contains("leg") || path.contains("flipper"));
        }
    }

    public static String key(String path, int index) {
        String id = path.isEmpty() ? "/" : path;
        return index==0 ? id : id+"#"+index;
    }

    public static String leaf(String path) {
        return path.substring(path.lastIndexOf('/')+1);
    }

    private static int priority(Box b) {
        return switch (leaf(b.path)) {
            case "body" -> 3;
            case "upper_body","body_front","torso","chest","base","cube","body_main","middle_body" -> 2;
            default -> 1;
        };
    }

    private static BodyPart zone(Box b) {
        String p=b.path, name=leaf(p);
        boolean left=p.contains("left") || !p.contains("right") && b.center().x>0;
        if (p.contains("head") || p.contains("skull") || p.contains("snout") || p.contains("nose")
                || p.contains("beak") || p.contains("mouth") || p.contains("ear_") || name.equals("bill")
                || name.equals("segment0") || name.equals("hat")) return HEAD;
        if (p.contains("arm") || p.contains("wing") || p.contains("tentacle") || p.contains("flipper")
                || p.contains("front_leg") || p.contains("front_foot") || p.contains("_fin"))
            return left ? LEFT_ARM : RIGHT_ARM;
        if (p.contains("leg") || p.contains("foot") || p.contains("haunch") || p.contains("paw"))
            return left ? LEFT_LEG : RIGHT_LEG;
        return TORSO;
    }

    private static final Comparator<Box> ROOT = Comparator.comparingInt(ModelRig::priority)
            .thenComparingDouble(Box::volume).thenComparing(Box::name);

    public static List<Segment> segments(Vec3 origin, List<Box> source) {
        List<Box> boxes=new ArrayList<>(source.size());
        for (Box b:source) {
            if (b.cosmetic() || !b.transform.isFinite()) continue;
            // Mesh variants may contain two nested skin layers at the same pivot.
            // Only the outer layer should take a hit or collide with terrain.
            boolean covered=false;
            for (Box other:source) {
                if (other==b || !other.path.equals(b.path)) continue;
                if (other.min.x<=b.min.x && other.min.y<=b.min.y && other.min.z<=b.min.z
                        && other.max.x>=b.max.x && other.max.y>=b.max.y && other.max.z>=b.max.z
                        && (other.index<b.index || other.volume()>b.volume())) {
                    covered=true;
                    break;
                }
            }
            if (!covered && Math.abs(b.transform.determinant3x3())>1e-12f) boxes.add(b);
        }
        if (boxes.isEmpty()) return List.of();
        Box root=java.util.Collections.max(boxes,ROOT);
        // Ancestors precede children. Other cubes on one pivot attach to its primary solid.
        boxes.sort(Comparator.comparingInt((Box b) -> b==root ? -1 : b.path.length())
                .thenComparing(Box::path).thenComparing(Comparator.comparingDouble(Box::volume).reversed())
                .thenComparingInt(Box::index));
        Map<String,Integer> parents=new HashMap<>();
        List<Segment> parts=new ArrayList<>(boxes.size());
        for (Box b:boxes) {
            String p=b.path;
            while (!parents.containsKey(p) && !p.isEmpty()) p=p.substring(0,p.lastIndexOf('/'));
            int parent=parts.isEmpty() ? -1 : parents.getOrDefault(p,0);
            parents.putIfAbsent(b.path,parts.size());
            Vec3 c=b.center(), size=b.size();
            var center=b.transform.transformPosition((float)c.x,(float)c.y,(float)c.z,new Vector3f());
            var scale=b.transform.getScale(new Vector3f());
            var q=b.transform.getUnnormalizedRotation(new Quaternionf()).normalize().rotateX((float)Math.PI);
            var half=new Vec3(Math.max(.0125,size.x)*scale.x,Math.max(.0125,size.y)*scale.y,
                    Math.max(.0125,size.z)*scale.z).scale(.5);
            parts.add(new Segment(b.name(),zone(b),parent,origin.add(center.x,center.y,center.z),half,q));
        }
        return List.copyOf(parts);
    }
}
