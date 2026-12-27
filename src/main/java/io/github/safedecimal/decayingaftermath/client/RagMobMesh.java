package io.github.safedecimal.decayingaftermath.client;

import com.mojang.blaze3d.vertex.PoseStack;
import io.github.safedecimal.decayingaftermath.anatomy.ModelRig;
import io.github.safedecimal.decayingaftermath.anatomy.Segment;
import io.github.safedecimal.decayingaftermath.client.mixin.RagMaterialAccessor;
import io.github.safedecimal.decayingaftermath.ragdola.RagBody;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.Consumer;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.Model;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.SubmitNodeStorage;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.texture.UvMapping;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.core.Direction;
import net.minecraft.client.renderer.texture.OverlayTexture;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** Bind vanilla cuboids and their original UVs to the server skeleton, once per baked model.
 * Never submit the shared renderer model: another entity can animate it before the deferred draw. */
public final class RagMobMesh {
    private record Variant(int id,Mesh mesh) {}
    private static final Map<ModelPart, List<Variant>> CACHE = new WeakHashMap<>();
    // A deferred Model submit retains the ETF render state. A bare ModelPart
    // submit has no entity, so random skins and emissive passes can be lost.
    record Piece(Matrix4f bind, Model<EntityRenderState> model, boolean decoration) {
        Piece(Matrix4f bind, List<ModelPart.Cube> cubes, boolean decoration) {
            this(bind,new Model<EntityRenderState>(new ModelPart(List.copyOf(cubes),Map.of()),RenderTypes::entityCutout) {},
                    decoration);
        }
    }
    record Mesh(List<String> names, List<Segment.Slice> slices, List<Group> groups) {
        boolean matches(List<Segment> pose) {
            if (pose.size() != names.size()) return false;
            for (int i = 0; i < pose.size(); i++) if (!pose.get(i).name().equals(names.get(i))
                    || !pose.get(i).slice().equals(slices.get(i))) return false;
            return true;
        }
    }

    static final class Group {
        final int index;
        final List<Piece> pieces = new ArrayList<>();
        final Vector3f min = new Vector3f(Float.POSITIVE_INFINITY);
        final Vector3f max = new Vector3f(Float.NEGATIVE_INFINITY);
        Group(int index) { this.index = index; }

        void add(Matrix4f bind, List<ModelPart.Cube> cubes) {
            pieces.add(new Piece(bind,cubes,false));
            var lo = new Vector3f();
            for (var cube : cubes) {
                for (var face : cube.polygons) if (face!=null) for (var vertex : face.vertices()) {
                    bind.transformPosition(vertex.worldX(), vertex.worldY(), vertex.worldZ(), lo);
                    min.min(lo);
                    max.max(lo);
                }
            }
        }

        void position(PoseStack matrix, EntityRenderState state, List<Segment> pose) {
            Segment part = pose.get(index);
            if (index == 0 && pose.size() == 2 && part.name().equals("body") && pose.get(1).name().equals("head")) {
                // Slimes have two contact volumes but only one continuous transparent skin.
                Segment top = pose.get(1);
                part = new Segment("body", part.part(), -1, part.center().lerp(top.center(), .5),
                        part.half().add(0, top.half().y, 0), part.rotation());
            }
            matrix.translate(part.center().x - state.x, part.center().y - state.y, part.center().z - state.z);
            matrix.rotate(part.rotation());
            float sx = (float)(2 * part.half().x / Math.max(.0125f, max.x - min.x));
            float sy = (float)(2 * part.half().y / Math.max(.0125f, max.y - min.y));
            float sz = (float)(2 * part.half().z / Math.max(.0125f, max.z - min.z));
            matrix.scale(sx, -sy, -sz);
            matrix.translate(-.5f * (min.x + max.x), -.5f * (min.y + max.y), -.5f * (min.z + max.z));
        }
    }

    private RagMobMesh() {}

    private record Layer(Mesh mesh, RenderType material, RenderType translucent, int tint, UvMapping uv, int light) {}
    private record Costume(Object renderer, List<Layer> layers, Group[] fit) {}
    private static final Map<RagBody.Appearance, Costume> COSTUMES = new WeakHashMap<>();

    public static boolean submit(EntityRenderState state, List<Segment> pose, PoseStack matrix,
                                 SubmitNodeCollector out, float fade, RagBody.Appearance appearance,
                                 Object renderer, Consumer<SubmitNodeCollector> collect) {
        if (pose.isEmpty() || state.entityType == null) return false;
        if (fade <= 0 || state instanceof LivingEntityRenderState living && living.isInvisibleToPlayer) return true;
        Costume costume = appearance == null ? null : COSTUMES.get(appearance);
        if (costume == null || costume.renderer != renderer ||
                !costume.layers.isEmpty() && !costume.layers.getFirst().mesh.matches(pose)) {
            // Ask the original renderer which model, textures and overlays belong to this variant.
            // Keep only model draws: death rays, name tags, shadows and leashes must not be replayed.
            var storage = new SubmitNodeStorage();
            collect.accept(storage);
            var layers = new ArrayList<Layer>();
            storage.drainPhases(phase -> phase.sortInto((node, last) -> {
                if (!(node instanceof ModelFeatureRenderer.Submit<?> draw) || draw.renderType().isOutline()
                        || !(draw.model() instanceof EntityModel<?> model)) return;
                var root = model.root();
                Mesh mesh = mesh(root,pose);
                if (!mesh.groups.isEmpty()) layers.add(new Layer(mesh, draw.renderType(),
                        fadeType(draw.renderType()), draw.tintedColor(), draw.uvMapping(), draw.lightCoords()));
            }));
            // Fit all layers in a shared bind frame. A smaller inner cube, a saddle or an
            // armor detail must not be stretched independently to fill the entire bone.
            Group[] fit = new Group[pose.size()];
            for (var layer : layers) for (var group : layer.mesh.groups) {
                if (fit[group.index] == null) fit[group.index] = new Group(group.index);
                fit[group.index].min.min(group.min);
                fit[group.index].max.max(group.max);
            }
            costume = new Costume(renderer, List.copyOf(layers), fit);
            if (appearance != null && !layers.isEmpty()) COSTUMES.put(appearance, costume);
        }
        if (costume.layers.isEmpty()) return false;
        for (Layer layer : costume.layers) {
            int alpha = Math.clamp(Math.round(fade * (layer.tint >>> 24)), 0, 255);
            if (alpha == 0) continue;
            int color = (alpha << 24) | (layer.tint & 0xffffff);
            var material = fade < 1 ? layer.translucent : layer.material;
            for (Group group : layer.mesh.groups) {
                if (!costume.fit[group.index].min.isFinite()) continue;
                matrix.pushPose();
                costume.fit[group.index].position(matrix, state, pose);
                for (Piece piece : group.pieces) {
                    matrix.pushPose();
                    matrix.mulPose(piece.bind);
                    out.submitModel(piece.model,state,matrix,material,layer.light>=15728880?layer.light:state.lightCoords,
                            OverlayTexture.NO_OVERLAY,color,layer.uv,state.outlineColor);
                    matrix.popPose();
                }
                matrix.popPose();
            }
        }
        return true;
    }

    static Mesh mesh(ModelPart root, List<Segment> pose) {
        var pack = RagPackMesh.source(root);
        var variants=CACHE.computeIfAbsent(root,ignored -> new ArrayList<>());
        for (var candidate:variants) if (candidate.id==pack.variant() && candidate.mesh.matches(pose))
            return candidate.mesh;
        Mesh mesh=pack.vanilla()==null ? bind(root,pose) : RagPackMesh.bind(root,pack.vanilla(),pose);
        if (!mesh.groups.isEmpty()) {
            if (variants.size()>=24) variants.removeFirst();
            variants.add(new Variant(pack.variant(),mesh));
        }
        return mesh;
    }

    private static RenderType fadeType(RenderType material) {
        if (material.hasBlending() || !(material instanceof RagMaterialAccessor access)) return material;
        if ((Object) access.abjection$setup() instanceof RagMaterialAccessor.Setup setup
                && setup.abjection$textures().get("Sampler0") instanceof RagMaterialAccessor.Texture texture)
            return RenderTypes.entityTranslucent(texture.abjection$location());
        return material;
    }

    static Mesh bind(ModelPart root, List<Segment> pose) {
        Map<String, Integer> names = new HashMap<>();
        for (int i = 0; i < pose.size(); i++) names.put(pose.get(i).name(), i);
        Map<String, List<ModelPart.Cube>> paths = new LinkedHashMap<>();
        root.visit(new PoseStack(), (ignored, path, index, cube) ->
                paths.computeIfAbsent(path, key -> new ArrayList<>()).add(cube));
        Map<Integer, Group> groups = new LinkedHashMap<>();
        boolean hasPathKeys = names.keySet().stream().anyMatch(name -> name.startsWith("/"));
        for (var entry : paths.entrySet()) {
            String path = entry.getKey();
            // Illagers ship both crossed and individual arms in one mesh.
            if (path.startsWith("/arms") && root.hasChild("left_arm") && names.containsKey("left_arm")) continue;
            Matrix4f transform = new Matrix4f();
            ModelPart node = root;
            int target = 0;
            for (String name : path.split("/", -1)) {
                if (!name.isEmpty()) {
                    node = node.getChild(name);
                    if (name.equals("head") && node.hasChild("tail0")) target = 0;
                    else target = names.getOrDefault(alias(name, names), target);
                }
                var p = node.getInitialPose();
                transform.translate(p.x() / 16, p.y() / 16, p.z() / 16)
                        .rotateZYX(p.zRot(), p.yRot(), p.xRot()).scale(p.xScale(), p.yScale(), p.zScale());
            }
            if (names.containsKey("left_leg_4") && path.endsWith("_leg")) {
                // The rig already supplies the spread of spider legs. Bind the model's X axis
                // to local down before applying the simulated rotation.
                transform.rotationZ(path.startsWith("/left") ? 1.5707964f : -1.5707964f);
            }
            if (path.equals("/arms") && names.containsKey("left_arm") && names.containsKey("right_arm")) {
                for (var cube : entry.getValue()) {
                    int arm = names.get(cube.minX + cube.maxX > 0 ? "left_arm" : "right_arm");
                    groups.computeIfAbsent(arm, Group::new).add(transform, List.of(cube));
                }
            } else {
                for (int cubeIndex = 0; cubeIndex < entry.getValue().size(); cubeIndex++) {
                    var cube = entry.getValue().get(cubeIndex);
                    Integer exact = names.get(ModelRig.key(path, cubeIndex));
                    if (exact != null) groups.computeIfAbsent(exact, Group::new).add(new Matrix4f(),
                            List.of(crop(cube,pose.get(exact).slice())));
                    else if (!hasPathKeys) groups.computeIfAbsent(target, Group::new).add(transform, List.of(cube));
                    else if (!path.isEmpty() && (cube.minX == cube.maxX || cube.minY == cube.maxY || cube.minZ == cube.maxZ)) {
                        // The Warden's ribs and tendrils are planes. They have no collision volume
                        // and must never stretch the torso/head fit. Their local pivot also exists
                        // on the emissive layer, even where its parent has no drawn cube.
                        var parent = names.get(ModelRig.key(path.substring(0, path.lastIndexOf('/')), 0));
                        if (parent == null) continue;
                        var p = node.getInitialPose();
                        var local = new Matrix4f().translation(p.x()/16, p.y()/16, p.z()/16)
                                .rotateZYX(p.zRot(), p.yRot(), p.xRot()).scale(p.xScale(), p.yScale(), p.zScale());
                        groups.computeIfAbsent(parent, Group::new).pieces.add(
                                new Piece(local, List.of(cube), true));
                    }
                }
            }
        }
        return new Mesh(pose.stream().map(Segment::name).toList(),pose.stream().map(Segment::slice).toList(),
                List.copyOf(groups.values()));
    }

    /** Cut both the cube and its UV interval. Never mutate the shared vanilla cube or stretch
     * the entire arm texture over each of the two pieces. */
    static ModelPart.Cube crop(ModelPart.Cube source, Segment.Slice slice) {
        if (slice.equals(Segment.Slice.FULL) || source.polygons.length==0) return source;
        var faces=EnumSet.allOf(Direction.class);
        while (faces.size()>source.polygons.length) faces.remove(faces.iterator().next());
        var copy=new ModelPart.Cube(0,0,0,0,0,1,1,1,0,0,0,false,16,16,faces);
        float min=Float.POSITIVE_INFINITY,max=Float.NEGATIVE_INFINITY;
        for (var face:source.polygons) for (var v:face.vertices()) {
            min=Math.min(min,v.y());
            max=Math.max(max,v.y());
        }
        for (int i=0;i<source.polygons.length;i++) {
            var face=source.polygons[i];
            var original=face.vertices();
            var result=original.clone();
            for (int j=0;j<original.length;j++) {
                var v=original[j];
                float t=(v.y()==min?slice.start():slice.end())/16f;
                float u=v.u(),uv=v.v();
                for (var other:original) if (other.x()==v.x() && other.z()==v.z() && other.y()!=v.y()) {
                    float blend=v.y()==min?t:1-t;
                    u+=(other.u()-u)*blend;
                    uv+=(other.v()-uv)*blend;
                    break;
                }
                result[j]=new ModelPart.Vertex(v.x(),min+(max-min)*t,v.z(),u,uv);
            }
            copy.polygons[i]=new ModelPart.Polygon(result,face.normal());
        }
        return copy;
    }

    // Unnamed details (horns, beaks, hats, etc.) inherit the nearest matching ancestor.
    private static String alias(String name, Map<String, Integer> names) {
        if (names.containsKey(name)) return name;
        if (name.startsWith("tentacle") && name.length() > 8) return "tentacle_" + name.substring(8);
        if (name.startsWith("part") && name.length() > 4) return "rod_" + name.substring(4);
        if (name.startsWith("neck") || name.equals("head_parts") && names.containsKey("neck")) return "neck";
        if (name.startsWith("segment") && names.containsKey("tail_0")) {
            return switch (name) {
                case "segment0" -> "head";
                case "segment1", "segment2" -> "body";
                case "segment3" -> "tail_0";
                case "segment4" -> "tail_1";
                default -> "tail_2";
            };
        }
        if (name.startsWith("tail") && names.containsKey("tail_3"))
            return switch (name) {
                case "tail0", "tail1", "tail2", "tail3" -> "tail_1";
                case "tail4", "tail5", "tail6", "tail7" -> "tail_2";
                default -> "tail_3";
            };
        if (name.startsWith("tail")) return "tail";
        if (names.containsKey("left_leg_1") && name.endsWith("_leg")) {
            String side = name.startsWith("left") ? "left" : "right";
            return side + "_leg_" + (name.contains("middle_front") ? 2 : name.contains("middle_hind") ? 3
                    : name.contains("front") ? 1 : 4);
        }
        return switch (name) {
            case "upper_body" -> "chest";
            case "left_head" -> "head_left";
            case "right_head" -> "head_right";
            case "center_head", "beak", "nose", "hat", "bill", "red_thing", "head_parts" -> "head";
            case "left_fin" -> "fin_left";
            case "right_fin" -> "fin_right";
            case "left_front_leg", "left_hind_leg" -> "left_leg";
            case "right_front_leg", "right_hind_leg" -> "right_leg";
            case "left_haunch" -> "left_hind_leg";
            case "right_haunch" -> "right_hind_leg";
            case "lid" -> "shell";
            default -> name;
        };
    }
}
