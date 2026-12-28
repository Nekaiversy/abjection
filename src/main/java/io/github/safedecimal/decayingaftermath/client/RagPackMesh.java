package io.github.safedecimal.decayingaftermath.client;

import com.mojang.blaze3d.vertex.PoseStack;
import io.github.safedecimal.decayingaftermath.anatomy.ModelRig;
import io.github.safedecimal.decayingaftermath.anatomy.Segment;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** Bind replacement cuboids to the original layer in its unanimated model space.
 * A pack may put a head under the nose or split a leg into several nested meshes.
 * Neither the pack's animation nor the previous entity's pose belongs on a corpse. */
final class RagPackMesh {
    private RagPackMesh() {}

    record Source(ModelPart vanilla, int variant) {}
    private static final Source NATIVE = new Source(null,0);

    // These are public EMF fields. Avoid a classpath dependency on either EMF or
    // ETF, including during bootstrap on clients with only a texture pack.
    private record Access(Field reference, Field variant) {}
    private static final ClassValue<Access> ACCESS = new ClassValue<>() {
        @Override protected Access computeValue(Class<?> type) {
            if (type.getName().startsWith("traben.entity_model_features.")) {
                try {
                    return new Access(type.getField("vanillaRoot"),type.getField("currentModelVariant"));
                } catch (NoSuchFieldException ignored) {
                    // A different model API can still use the normal path binder.
                }
            }
            return new Access(null,null);
        }
    };

    static Source source(ModelPart root) {
        var access=ACCESS.get(root.getClass());
        if (access.reference()!=null) {
            try {
                if (access.reference().get(root) instanceof ModelPart vanilla && vanilla!=root)
                    return new Source(vanilla,access.variant().getInt(root));
            } catch (IllegalAccessException | IllegalArgumentException ignored) {
                // Keep optional mod versions with different contracts usable.
            }
        }
        return NATIVE;
    }

    private record Box(String path, String key, ModelPart.Cube cube, Matrix4f frame,
                       Vector3f center, Vector3f size) {
        double score(Box skin) {
            // A shared pivot can contain several independent boxes (folded
            // arms). Shape breaks ties between overlapping clothes and skin.
            double distance=center.distanceSquared(skin.center)+.25*size.distanceSquared(skin.size);
            if (path.equals(skin.path) && key.equals(skin.key)) return 0;
            if (skin.path.startsWith(path+"/")) distance*=.7;
            return distance;
        }
    }

    private static List<Box> boxes(ModelPart root) {
        var result=new ArrayList<Box>();
        root.visit(new PoseStack(),(ignored,path,index,cube)->{
            var frame=initialFrame(root,path);
            if (frame==null || !frame.isFinite() || Math.abs(frame.determinant3x3())<1e-10f) return;
            var min=new Vector3f(Float.POSITIVE_INFINITY);
            var max=new Vector3f(Float.NEGATIVE_INFINITY);
            var point=new Vector3f();
            // Some custom cubes keep dummy bounds. Only their polygon vertices
            // describe the actual replacement geometry.
            for (var face:cube.polygons) {
                if (face==null) continue;
                for (var v:face.vertices()) {
                    frame.transformPosition(v.worldX(),v.worldY(),v.worldZ(),point);
                    min.min(point);
                    max.max(point);
                }
            }
            if (!min.isFinite() || !max.isFinite()) return;
            var size=max.sub(min,new Vector3f());
            if (size.lengthSquared()<1e-12f) return;
            result.add(new Box(path,ModelRig.key(path,index),cube,frame,min.add(max).mul(.5f),size));
        });
        return result;
    }

    static Matrix4f initialFrame(ModelPart node,String path) {
        var frame=new Matrix4f();
        for (String name:path.split("/",-1)) {
            if (!name.isEmpty()) {
                if (!node.hasChild(name)) return null;
                node=node.getChild(name);
            }
            var p=node.getInitialPose();
            frame.translate(p.x()/16,p.y()/16,p.z()/16).rotateZYX(p.zRot(),p.yRot(),p.xRot())
                    .scale(p.xScale(),p.yScale(),p.zScale());
        }
        return frame;
    }

    static RagMobMesh.Mesh bind(ModelPart root,ModelPart vanilla,List<Segment> pose) {
        var fallback=RagMobMesh.bind(vanilla,pose);
        if (pose.isEmpty() || !pose.getFirst().name().startsWith("/")) return RagMobMesh.bind(root,pose);
        var reference=boxes(vanilla);
        if (reference.isEmpty()) return fallback;
        // Match against the entire intact model first. Looking only at surviving
        // segments would glue every missing leg to the nearest torso or stump.
        Map<String,Integer> present=new HashMap<>();
        for (int i=0;i<pose.size();i++) present.put(pose.get(i).name(),i);
        Map<Integer,List<RagMobMesh.Piece>> parts=new HashMap<>();
        for (var skin:boxes(root)) {
            Box best=null;
            double distance=Double.POSITIVE_INFINITY;
            for (var anchor:reference) {
                double cost=anchor.score(skin);
                if (cost<distance) {
                    distance=cost;
                    best=anchor;
                }
            }
            if (best==null) continue;
            var index=present.get(best.key);
            // Decorative planes such as Warden tendrils share their parent's
            // frame. Keep the existing plane handling on those layers.
            if (index==null || !pose.get(index).slice().equals(Segment.Slice.FULL)) continue;
            var bind=new Matrix4f(best.frame).invert().mul(skin.frame);
            parts.computeIfAbsent(index,k->new ArrayList<>()).add(new RagMobMesh.Piece(bind,List.of(skin.cube),false));
        }
        // Use reference bounds for ALL layers. Eyes, clothes and profession
        // overlays keep their actual offset. Cut segments use the clipped native
        // skin so no accessory spans the severed gap or respawns a missing limb.
        for (var group:fallback.groups()) {
            var pieces=parts.get(group.index);
            if (pieces==null || !group.min.isFinite()) continue;
            group.pieces.removeIf(piece->!piece.decoration());
            group.pieces.addAll(pieces);
        }
        return fallback;
    }
}
