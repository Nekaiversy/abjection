package io.github.safedecimal.decayingaftermath.tools;

import com.google.gson.Gson;
import com.mojang.blaze3d.vertex.PoseStack;
import java.io.IOException;
import java.lang.reflect.ParameterizedType;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;
import net.minecraft.SharedConstants;
import net.minecraft.client.model.geom.LayerDefinitions;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;

/** Build-only extraction: the dedicated server needs pivots and local collision boxes, never client classes. */
public final class RigGenerator {
    private record Part(String path, float[] pose, List<float[]> boxes) {}
    private record Rigs(Map<String,String> types, Map<String,List<Part>> layers) {}

    public static void main(String[] args) throws IOException, ReflectiveOperationException {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        var types = entityLayers();
        var locations = new TreeMap<String,ModelLayerLocation>();
        for (var field : ModelLayers.class.getFields()) {
            if (field.getType() == ModelLayerLocation.class)
                locations.put(field.getName(), (ModelLayerLocation) field.get(null));
        }
        var selected = new TreeSet<>(types.values());
        selected.addAll(List.of("COLD_PIG", "COLD_CHICKEN", "COLD_COW", "WARM_COW",
                "ZOMBIE_NAUTILUS_CORAL", "PUFFERFISH_MEDIUM", "PUFFERFISH_BIG",
                "SALMON_SMALL", "SALMON_LARGE", "TROPICAL_FISH_LARGE", "SULFUR_CUBE_SMALL",
                "PLAYER_SLIM", "SHEEP_WOOL", "SHEEP_BABY_WOOL", "SHEEP_WOOL_UNDERCOAT",
                "SLIME_OUTER", "COPPER_GOLEM_RUNNING", "COPPER_GOLEM_SITTING", "COPPER_GOLEM_STAR"));
        for (var layer : List.copyOf(selected)) {
            if (locations.containsKey(layer + "_BABY")) selected.add(layer + "_BABY");
        }
        for (var layer : List.copyOf(selected)) {
            for (String suffix : List.of("_NO_HAT", "_OUTER_LAYER")) {
                if (locations.containsKey(layer + suffix)) selected.add(layer + suffix);
            }
        }

        var definitions = LayerDefinitions.createRoots();
        var layers = new TreeMap<String,List<Part>>();
        for (var name : selected) {
            var location = locations.get(name);
            if (location == null || !definitions.containsKey(location))
                throw new IllegalStateException("Missing Minecraft collision layer " + name);
            var parts = collect(definitions.get(location).bakeRoot());
            if (parts.isEmpty()) throw new IllegalStateException("Empty collision layer " + name);
            layers.put(name, parts);
        }

        Path output = Path.of(args[0]);
        Files.createDirectories(output.toAbsolutePath().getParent());
        try (var writer = Files.newBufferedWriter(output)) {
            new Gson().toJson(new Rigs(types, layers), writer);
        }
        System.out.println("Abjection collision metadata: " + types.size() + " types, " + layers.size() + " layers");
    }

    private static Map<String,String> entityLayers() throws IllegalAccessException {
        var result = new TreeMap<String,String>();
        // EntityTypes exposes EntityType<ConcreteMob>. Use its generic signatures so no level or entity is created.
        for (var field : EntityTypes.class.getFields()) {
            if (field.getType() != EntityType.class) continue;
            var type = (EntityType<?>) field.get(null);
            if (type == EntityTypes.ENDER_DRAGON) continue; // Multi-part boss with world-space segments.
            var signature = (ParameterizedType) field.getGenericType();
            var entityClass = signature.getActualTypeArguments()[0];
            if (type != EntityTypes.MANNEQUIN &&
                    (!(entityClass instanceof Class<?> clazz) || !Mob.class.isAssignableFrom(clazz))) continue;
            String id = BuiltInRegistries.ENTITY_TYPE.getKey(type).getPath();
            result.put(id, switch (id) {
                case "camel_husk" -> "CAMEL";
                case "mannequin" -> "PLAYER";
                case "pufferfish" -> "PUFFERFISH_SMALL";
                case "tropical_fish" -> "TROPICAL_FISH_SMALL";
                default -> id.toUpperCase(Locale.ROOT);
            });
        }
        if (result.isEmpty()) throw new IllegalStateException("No mob types found in EntityTypes");
        return result;
    }

    private static List<Part> collect(ModelPart root) {
        // Lexicographic paths give stable output with ancestors first. visit() skips boxless pivots,
        // so follow each path from the root and include every intermediate transform explicitly.
        var parts = new TreeMap<String,Part>();
        root.visit(new PoseStack(), (ignored, path, index, cube) -> {
            ModelPart node = root;
            if (!parts.containsKey("")) parts.put("", part("", root));
            if (!path.isEmpty() && !parts.containsKey(path)) {
                String prefix = "";
                for (String child : path.substring(1).split("/")) {
                    node = node.getChild(child);
                    prefix += "/" + child;
                    if (!parts.containsKey(prefix)) parts.put(prefix, part(prefix, node));
                }
            }
            var boxes = parts.get(path).boxes();
            if (index != boxes.size()) throw new IllegalStateException("Unexpected cube order at " + path);
            boxes.add(bounds(cube));
        });
        return List.copyOf(parts.values());
    }

    private static Part part(String path, ModelPart node) {
        var p = node.getInitialPose();
        return new Part(path, new float[]{p.x(), p.y(), p.z(), p.xRot(), p.yRot(), p.zRot(),
                p.xScale(), p.yScale(), p.zScale()}, new ArrayList<>());
    }

    private static float[] bounds(ModelPart.Cube cube) {
        // Cube.min* and max* omit inflation. Bounds of the final vertices include it, even on mirrored parts.
        float x0 = Float.POSITIVE_INFINITY, y0 = x0, z0 = x0;
        float x1 = Float.NEGATIVE_INFINITY, y1 = x1, z1 = x1;
        for (var face : cube.polygons) {
            for (var vertex : face.vertices()) {
                float x = vertex.worldX() * 16, y = vertex.worldY() * 16, z = vertex.worldZ() * 16;
                x0 = Math.min(x0, x); y0 = Math.min(y0, y); z0 = Math.min(z0, z);
                x1 = Math.max(x1, x); y1 = Math.max(y1, y); z1 = Math.max(z1, z);
            }
        }
        return new float[]{x0, y0, z0, x1, y1, z1};
    }
}
