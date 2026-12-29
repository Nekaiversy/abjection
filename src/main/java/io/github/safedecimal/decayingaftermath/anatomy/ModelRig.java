package io.github.safedecimal.decayingaftermath.anatomy;

import io.github.safedecimal.decayingaftermath.medical.BodyPart;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import static io.github.safedecimal.decayingaftermath.medical.BodyPart.*;

/** Common conversion for the animated model and the dedicated server. No client class references. */
public final class ModelRig {
    private ModelRig() {}

    private static final float PIXEL = 1f / 16;
    private static final float MODEL_FLOOR = 1.501f;

    enum Gait { GENERIC, HUMANOID, ZOMBIE, ENDERMAN, SPIDER, IRON_GOLEM, QUADRUPED, VILLAGER, WARDEN, BIRD }

    record Motion(float headYaw, float headPitch, float headDrop,
                  float walkPosition, float walkSpeed, float age,boolean aggressive,float swing) {
        Motion(float headYaw,float headPitch,float headDrop,float walkPosition,float walkSpeed,float age) {
            this(headYaw,headPitch,headDrop,walkPosition,walkSpeed,age,false,0);
        }
    }

    /** Build collision boxes from vanilla model layer metadata baked during resource processing. */
    static List<Segment> segments(Vec3 origin, List<Profiles.ModelPart> source, Quaternionf frame,
                                  float scale, Gait gait, Motion motion) {
        return segments(origin, source, frame, scale, gait, motion, null);
    }

    static List<Segment> segments(Vec3 origin, List<Profiles.ModelPart> source, Quaternionf frame,
                                  float scale, Gait gait, Motion motion, AquaticPose aquatic) {
        // LivingEntityRenderer applies a 180-degree yaw, flips X and Y, and moves the model up
        // from its pixel-space floor. After removing the body yaw this is a flip of Y and Z.
        Matrix4f root = new Matrix4f().rotation(frame).scale(scale);
        if (aquatic != null) aquatic.rotateBody(root, motion.age());
        root.translate(0, MODEL_FLOOR, 0).scale(1, -1, -1);
        Map<String,Matrix4f> transforms = new HashMap<>();
        List<Box> boxes = new ArrayList<>();
        float walkPhase = motion.walkPosition() * (gait == Gait.WARDEN ? .8662f : .6662f);
        float walk = Mth.cos(walkPhase);
        float step = walk * motion.walkSpeed();
        float wardenStrength = Math.min(.5f, 3f * motion.walkSpeed());
        float wardenBodyStrength = Math.min(.35f, wardenStrength);
        float idle = motion.age() * .1f;
        for (var part : source) {
            float[] p = part.pose();
            String path = part.path();
            Matrix4f parent = path.isEmpty() ? root : transforms.get(path.substring(0, path.lastIndexOf('/')));
            String name = leaf(path);
            float y = p[1], xRot = p[3], yRot = p[4], zRot = p[5];
            if (aquatic == null && (name.equals("head") || name.equals("skull") || name.equals("center_head"))) {
                xRot += motion.headPitch();
                yRot += motion.headYaw();
                y += motion.headDrop();
            }
            if (aquatic == null) switch (gait) {
                case SPIDER -> {
                    if (name.endsWith("_leg")) {
                        float offset=name.endsWith("middle_hind_leg") ? Mth.PI :
                                name.endsWith("middle_front_leg") ? Mth.HALF_PI :
                                name.endsWith("front_leg") ? 3*Mth.HALF_PI : 0;
                        float magnitude=(name.startsWith("right_") ? .4f : -.4f)*motion.walkSpeed();
                        yRot-=Mth.cos(2*walkPhase+offset)*magnitude;
                        zRot+=Math.abs(Mth.sin(walkPhase+offset))*magnitude;
                    }
                }
                case IRON_GOLEM -> {
                    float wave=1.5f*Mth.triangleWave(motion.walkPosition(),13);
                    switch(name) {
                        case "right_arm" -> xRot=(-.2f+wave)*motion.walkSpeed();
                        case "left_arm" -> xRot=(-.2f-wave)*motion.walkSpeed();
                        case "right_leg" -> xRot=-wave*motion.walkSpeed();
                        case "left_leg" -> xRot=wave*motion.walkSpeed();
                    }
                }
                case HUMANOID, ZOMBIE, ENDERMAN, BIRD -> {
                    boolean right=name.startsWith("right_");
                    int side=right ? 1 : -1;
                    float opposite=Mth.cos(walkPhase+Mth.PI)*motion.walkSpeed();
                    if (name.equals("left_leg") || name.equals("right_leg")) {
                        xRot=1.4f*(right ? step : opposite);
                        if (gait!=Gait.BIRD) yRot=zRot=side*.005f;
                    } else if (name.equals("left_arm") || name.equals("right_arm")) {
                        if (gait==Gait.ZOMBIE) {
                            float strike=Mth.sin(motion.swing()*Mth.PI);
                            float back=1-motion.swing();
                            xRot=-Mth.PI/(motion.aggressive()?1.5f:2.25f)+1.2f*strike
                                    -.4f*Mth.sin((1-back*back)*Mth.PI);
                            yRot=-side*(.1f-.6f*strike);
                        } else xRot=right ? opposite : step;
                        xRot+=side*.05f*Mth.sin(motion.age()*.067f);
                        zRot=side*(.05f*Mth.cos(motion.age()*.09f)+.05f);
                    }
                    if (gait==Gait.ENDERMAN && (name.endsWith("_arm") || name.endsWith("_leg")))
                        xRot=Math.clamp(xRot*.5f,-.4f,.4f);
                }
                case QUADRUPED -> {
                    switch (name) {
                        case "right_hind_leg", "left_front_leg" -> xRot = walk * 1.4f * motion.walkSpeed();
                        case "left_hind_leg", "right_front_leg" ->
                                xRot = Mth.cos(walkPhase + Mth.PI) * 1.4f * motion.walkSpeed();
                    }
                }
                case VILLAGER -> {
                    // VillagerModel only swings the legs. The crossed sleeves and the
                    // baby's nested hands share a fixed pivot throughout the stride.
                    if (name.equals("right_leg")) xRot = walk * 1.4f * motion.walkSpeed() * .5f;
                    if (name.equals("left_leg")) xRot = Mth.cos(walkPhase + Mth.PI) * 1.4f * motion.walkSpeed() * .5f;
                }
                case WARDEN -> {
                    float sin = Mth.sin(walkPhase);
                    switch (name) {
                        case "body" -> {
                            xRot = walk * wardenBodyStrength + .025f * Mth.cos(idle);
                            zRot = .1f * sin * wardenStrength + .025f * Mth.sin(idle);
                        }
                        case "head" -> {
                            xRot += 1.2f * Mth.cos(walkPhase + Mth.HALF_PI) * wardenBodyStrength + .06f * Mth.sin(idle);
                            zRot += .3f * sin * wardenStrength + .06f * Mth.cos(idle);
                        }
                        case "left_leg" -> xRot = walk * wardenStrength;
                        case "right_leg" -> xRot = Mth.cos(walkPhase + Mth.PI) * wardenStrength;
                        case "left_arm" -> xRot = -.8f * walk * wardenStrength;
                        case "right_arm" -> xRot = -.8f * sin * wardenStrength;
                    }
                }
                case GENERIC -> {
                    if (name.endsWith("_hind_leg") || name.endsWith("_front_leg")) {
                        boolean forward = name.equals("right_hind_leg") || name.equals("left_front_leg");
                        xRot += step * (forward ? .62f : -.62f);
                    } else if (name.contains("leg") || name.contains("arm") || name.contains("wing") || name.contains("tail")) {
                        xRot += step * (name.contains("right") ? -.62f : .62f);
                    }
                }
            }
            Matrix4f transform = new Matrix4f(parent).translate(p[0] * PIXEL, y * PIXEL, p[2] * PIXEL);
            if (aquatic != null) aquatic.rotatePart(transform, name, motion, xRot, yRot, zRot);
            else transform.rotateZYX(zRot, yRot, xRot);
            transform.scale(p[6], p[7], p[8]);
            transforms.put(path, transform);
            for (int i = 0; i < part.boxes().size(); i++) {
                float[] b = part.boxes().get(i);
                boxes.add(new Box(path, i, transform, new Vec3(b[0] * PIXEL, b[1] * PIXEL, b[2] * PIXEL),
                        new Vec3(b[3] * PIXEL, b[4] * PIXEL, b[5] * PIXEL)));
            }
        }
        return segments(origin, boxes);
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
            // Segment axes point up and forward. The ragdoll mesh converts them back to the
            // cube's local down and back axes, so keep this correction even after transforming its center.
            var q=b.transform.getUnnormalizedRotation(new Quaternionf()).normalize().rotateX(Mth.PI);
            var half=new Vec3(Math.max(.0125,size.x)*scale.x,Math.max(.0125,size.y)*scale.y,
                    Math.max(.0125,size.z)*scale.z).scale(.5);
            parts.add(new Segment(b.name(),zone(b),parent,origin.add(center.x,center.y,center.z),half,q));
        }
        return List.copyOf(parts);
    }
}
