package io.github.safedecimal.decayingaftermath.anatomy;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import io.github.safedecimal.decayingaftermath.DecayingAftermath;
import io.github.safedecimal.decayingaftermath.medical.BodyPart;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.chicken.Chicken;
import net.minecraft.world.entity.animal.chicken.ChickenVariant;
import net.minecraft.world.entity.animal.cow.Cow;
import net.minecraft.world.entity.animal.fish.Pufferfish;
import net.minecraft.world.entity.animal.fish.Salmon;
import net.minecraft.world.entity.animal.fish.TropicalFish;
import net.minecraft.world.entity.animal.pig.Pig;
import net.minecraft.world.entity.animal.pig.PigVariant;
import net.minecraft.world.phys.Vec3;

/** Cached by entity type, never by instance. Optional overrides use local, dimension-relative coordinates. */
final class Profiles {
    enum Shape {
        HUMANOID, VILLAGER, GOLEM, QUADRUPED, HORSE, LONG_NECK, CREEPER, SPIDER, FLYER, BIRD,
        INSECT, FISH, TURTLE, GUARDIAN, SQUID, GHAST, CUBE, SHULKER, WITHER, BLAZE, BREEZE,
        STRIDER, WORM, SNOWMAN, NAUTILUS, AUTO
    }
    record Bone(String name, BodyPart part, int parent, Vec3 center, Vec3 size, Vec3 rotation) {}
    record Profile(Shape shape, String material, List<Bone> bones, double mass) {}
    record ModelPart(String path, float[] pose, List<float[]> boxes) {}
    private record ModelData(Map<String,String> types, Map<String,List<ModelPart>> layers) {}

    private static final class Overrides {
        private static final Map<String,Profile> VALUES = load();
    }
    private static final ModelData MODELS = loadModels();
    private static final Map<EntityType<?>,Profile> CACHE = new ConcurrentHashMap<>();
    private Profiles() {}

    static Profile of(LivingEntity entity) {
        return CACHE.computeIfAbsent(entity.getType(), Profiles::resolve);
    }
    static boolean overridden(LivingEntity entity) {
        return !Overrides.VALUES.isEmpty() && Overrides.VALUES.containsKey(BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()).toString());
    }

    static List<ModelPart> model(LivingEntity entity) {
        var key=BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType());
        if(!key.getNamespace().equals("minecraft"))return List.of();
        String id = key.getPath();
        String layer = MODELS.types().get(id);
        if (layer == null) return List.of();
        // The cold piglet and chick share the standard baby layers. Calves have their own variants.
        boolean baby = entity.isBaby();
        if (entity instanceof Salmon salmon) {
            layer = switch (salmon.getVariant()) {
                case SMALL -> "SALMON_SMALL";
                case LARGE -> "SALMON_LARGE";
                case MEDIUM -> "SALMON";
            };
        } else if (entity instanceof Pufferfish puffer) {
            layer = switch (puffer.getPuffState()) {
                case 0 -> "PUFFERFISH_SMALL";
                case 1 -> "PUFFERFISH_MEDIUM";
                default -> "PUFFERFISH_BIG";
            };
        } else if (entity instanceof TropicalFish fish && fish.getPattern().base() == TropicalFish.Base.LARGE) {
            layer = "TROPICAL_FISH_LARGE";
        } else if (id.equals("cow") && entity instanceof Cow cow) {
            layer = switch (cow.getVariant().value().modelAndTexture().model()) {
                case COLD -> "COLD_COW";
                case WARM -> "WARM_COW";
                case NORMAL -> layer;
            };
        } else if (!baby && entity instanceof Pig pig
                && pig.getVariant().value().modelAndTexture().model() == PigVariant.ModelType.COLD) {
            layer = "COLD_PIG";
        } else if (!baby && entity instanceof Chicken chicken
                && chicken.getVariant().value().modelAndTexture().model() == ChickenVariant.ModelType.COLD) {
            layer = "COLD_CHICKEN";
        }
        if (baby && MODELS.layers().containsKey(layer + "_BABY")) layer += "_BABY";
        return modelLayer(layer);
    }

    static List<ModelPart> modelLayer(String layer) {
        return MODELS.layers().getOrDefault(layer, List.of());
    }

    private static ModelData loadModels() {
        try(var stream=Profiles.class.getResourceAsStream("/abjection-rigs.json")) {
            if(stream==null)return new ModelData(Map.of(),Map.of());
            var root=JsonParser.parseReader(new InputStreamReader(stream)).getAsJsonObject();
            var types=new HashMap<String,String>();
            root.getAsJsonObject("types").entrySet().forEach(e->types.put(e.getKey(),e.getValue().getAsString()));
            var layers=new HashMap<String,List<ModelPart>>();
            for(var e:root.getAsJsonObject("layers").entrySet()) {
                var parts=new ArrayList<ModelPart>();
                for(var value:e.getValue().getAsJsonArray()) {
                    var part=value.getAsJsonObject();
                    var pose=new float[9];
                    var poseJson=part.getAsJsonArray("pose");
                    for(int i=0;i<pose.length;i++)pose[i]=poseJson.get(i).getAsFloat();
                    var boxes=new ArrayList<float[]>();
                    for(var box:part.getAsJsonArray("boxes")) {
                        var bounds=box.getAsJsonArray();
                        float[] values=new float[6];
                        for(int i=0;i<values.length;i++)values[i]=bounds.get(i).getAsFloat();
                        boxes.add(values);
                    }
                    parts.add(new ModelPart(part.get("path").getAsString(),pose,List.copyOf(boxes)));
                }
                layers.put(e.getKey(),List.copyOf(parts));
            }
            return new ModelData(Map.copyOf(types),Map.copyOf(layers));
        } catch(RuntimeException|IOException e) {
            DecayingAftermath.LOGGER.warn("Could not read generated mob rigs",e);
            return new ModelData(Map.of(),Map.of());
        }
    }

    private static Profile resolve(EntityType<?> type) {
        Identifier key = BuiltInRegistries.ENTITY_TYPE.getKey(type);
        Profile custom = Overrides.VALUES.get(key.toString());
        if (custom != null && !key.toString().equals("minecraft:player")) return custom;
        String id = key.getNamespace().equals("minecraft") ? key.getPath() : "";
        Shape shape = switch (id) {
            case "player","mannequin","armor_stand","bogged","drowned","enderman","frostbite","giant","husk",
                 "parched","piglin","piglin_brute","skeleton","stray","wither_skeleton","zombie","zombie_villager",
                 "zombified_piglin","vindicator","pillager","illusioner","evoker","allay","vex" -> Shape.HUMANOID;
            case "villager","wandering_trader","witch" -> Shape.VILLAGER;
            case "warden","iron_golem","copper_golem","creaking" -> Shape.GOLEM;
            case "armadillo","axolotl","cat","cow","fox","frog","goat","hoglin","mooshroom","ocelot","panda",
                 "pig","polar_bear","rabbit","ravager","sheep","sniffer","wolf","zoglin" -> Shape.QUADRUPED;
            case "horse","donkey","mule","skeleton_horse","zombie_horse" -> Shape.HORSE;
            case "camel","camel_husk","llama","trader_llama" -> Shape.LONG_NECK;
            case "creeper" -> Shape.CREEPER;
            case "spider","cave_spider" -> Shape.SPIDER;
            case "bat","phantom" -> Shape.FLYER;
            case "chicken","parrot" -> Shape.BIRD;
            case "bee" -> Shape.INSECT;
            case "cod","dolphin","pufferfish","salmon","tadpole","tropical_fish" -> Shape.FISH;
            case "turtle" -> Shape.TURTLE;
            case "guardian","elder_guardian" -> Shape.GUARDIAN;
            case "squid","glow_squid" -> Shape.SQUID;
            case "ghast","happy_ghast" -> Shape.GHAST;
            case "slime","magma_cube","sulfur_cube" -> Shape.CUBE;
            case "shulker" -> Shape.SHULKER;
            case "wither" -> Shape.WITHER;
            case "blaze" -> Shape.BLAZE;
            case "breeze" -> Shape.BREEZE;
            case "strider" -> Shape.STRIDER;
            case "silverfish","endermite" -> Shape.WORM;
            case "snow_golem" -> Shape.SNOWMAN;
            case "nautilus","zombie_nautilus" -> Shape.NAUTILUS;
            default -> Shape.AUTO;
        };
        String material = switch (id) {
            case "skeleton","bogged","parched","skeleton_horse","stray","wither","wither_skeleton" -> "bone";
            case "iron_golem","copper_golem" -> "metal";
            case "slime" -> "slime";
            case "magma_cube","blaze" -> "magma";
            case "sulfur_cube","breeze","creaking","snow_golem","armor_stand","shulker" -> "stone";
            default -> "flesh";
        };
        return new Profile(shape,material,List.of(),mass(id));
    }

    private static Map<String,Profile> load() {
        var path = FabricLoader.getInstance().getConfigDir().resolve("abjection/anatomy.json");
        if (!Files.isRegularFile(path)) return Map.of();
        var profiles = new HashMap<String,Profile>();
        try (var input = Files.newBufferedReader(path)) {
            for (var entry : JsonParser.parseReader(input).getAsJsonObject().entrySet()) {
                try {
                    profiles.put(entry.getKey(),read(entry.getKey(),entry.getValue().getAsJsonObject()));
                } catch (RuntimeException e) {
                    DecayingAftermath.LOGGER.warn("Ignoring anatomy profile {}: {}",entry.getKey(),e.getMessage());
                }
            }
        } catch (IOException | RuntimeException e) {
            DecayingAftermath.LOGGER.warn("Could not read {}",path,e);
        }
        return Map.copyOf(profiles);
    }

    private static double mass(String id) {
        return switch(id) {
            case "warden", "iron_golem", "ravager", "minecraft:warden", "minecraft:iron_golem", "minecraft:ravager" -> 2;
            case "allay", "vex", "bat", "minecraft:allay", "minecraft:vex", "minecraft:bat" -> .6;
            default -> 1;
        };
    }

    private static Profile read(String id,JsonObject obj) {
        var shape = obj.has("shape") ? Shape.valueOf(obj.get("shape").getAsString().toUpperCase(Locale.ROOT)) : Shape.AUTO;
        String material = obj.has("material") ? obj.get("material").getAsString() : "flesh";
        if (!Set.of("flesh","bone","metal","slime","magma","stone").contains(material))
            throw new IllegalArgumentException("Unknown material");
        List<Bone> bones = new ArrayList<>();
        Set<String> names = new HashSet<>();
        if (obj.has("segments")) {
            var entries = obj.getAsJsonArray("segments");
            if (entries.isEmpty() || entries.size()>64) throw new IllegalArgumentException("Expected 1..64 segments");
            for (var value : entries) {
                var bone = value.getAsJsonObject();
                String name = bone.get("name").getAsString();
                int parent = bone.get("parent").getAsInt();
                if (!name.matches("[a-z0-9_]{1,64}") || name.equals("lower_torso") || !names.add(name)
                        || (bones.isEmpty() ? parent!=-1 : parent<0 || parent>=bones.size()))
                    throw new IllegalArgumentException("Invalid name or parent: " + name);
                var part = BodyPart.valueOf(bone.get("part").getAsString().toUpperCase(Locale.ROOT));
                Vec3 center = readVector(bone.getAsJsonArray("center"),-2,2);
                Vec3 size = readVector(bone.getAsJsonArray("size"),.01,4);
                Vec3 rotation = bone.has("rotation") ? readVector(bone.getAsJsonArray("rotation"),-360,360) : Vec3.ZERO;
                bones.add(new Bone(name,part,parent,center,size,rotation));
            }
        }
        double mass=obj.has("mass")?obj.get("mass").getAsDouble():mass(id);
        if(!Double.isFinite(mass)||mass<.5||mass>4)throw new IllegalArgumentException("Expected mass in .5..4");
        return new Profile(shape,material,List.copyOf(bones),mass);
    }

    private static Vec3 readVector(JsonArray json, double min, double max) {
        if (json.size()!=3) throw new IllegalArgumentException("Expected three components");
        for (var value : json) {
            double d = value.getAsDouble();
            if (!Double.isFinite(d) || d<min || d>max) throw new IllegalArgumentException("Component outside range");
        }
        return new Vec3(json.get(0).getAsDouble(),json.get(1).getAsDouble(),json.get(2).getAsDouble());
    }
}
