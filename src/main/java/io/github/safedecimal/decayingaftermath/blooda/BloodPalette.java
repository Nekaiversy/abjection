package io.github.safedecimal.decayingaftermath.blooda;

import com.google.gson.JsonParseException;
import io.github.safedecimal.decayingaftermath.DecayingAftermath;
import java.io.IOException;
import java.io.Reader;
import java.util.EnumMap;
import java.util.Locale;
import java.util.Map;
import net.fabricmc.fabric.api.resource.v1.ResourceLoader;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraft.server.packs.resources.ResourceProvider;
import net.minecraft.util.StrictJsonParser;

/** Client-only pigment replacements. Never write the remapped color back to the simulation. */
public final class BloodPalette {
    private static final Identifier FILE = Identifier.fromNamespaceAndPath(DecayingAftermath.MOD_ID, "blooda/palette.json");
    private static volatile Map<Pigment, Integer> overrides = Map.of();

    private BloodPalette() {}

    enum Pigment {
        RED(BloodColor.DEFAULT), SLIME(BloodColor.SLIME), CREEPER, ALLAY, WARDEN, ZOMBIE, HUSK,
        DROWNED, ZOMBIFIED_PIGLIN, ENDERMAN, SPIDER, GUARDIAN, PHANTOM, GHAST, WITCH;

        private static final Pigment[] ALL = values();
        final int peak;
        final int hue;

        Pigment() { this(0); }

        Pigment(int rgb) {
            if (rgb == 0) rgb = BloodColor.mob(Identifier.withDefaultNamespace(name().toLowerCase(Locale.ROOT)),
                    BloodDelta.CAPILLARY, 1, 1);
            peak = peak(rgb);
            hue = scale(rgb, 255, peak);
        }
    }

    public static void register() {
        ResourceLoader.get(PackType.CLIENT_RESOURCES).registerReloadListener(FILE,
                (ResourceManagerReloadListener) resources -> overrides = load(resources));
    }

    public static int map(int rgb) {
        return map(rgb, overrides);
    }

    static int map(int rgb, Map<Pigment, Integer> palette) {
        if (palette.isEmpty() || (rgb & 0xFFFFFF) == 0) return rgb;
        // Only RGB crosses the network. Compare channel ratios, not brightness, so dark drops
        // and bright splashes use the same palette entry. Include unmodified pigments as well.
        int source = rgb & 0xFFFFFF;
        int sourcePeak = peak(source);
        int hue = scale(source, 255, sourcePeak);
        Pigment nearest = Pigment.RED;
        int best = Integer.MAX_VALUE;
        for (Pigment pigment : Pigment.ALL) {
            int r = (hue >> 16) - (pigment.hue >> 16);
            int g = ((hue >> 8) & 255) - ((pigment.hue >> 8) & 255);
            int b = (hue & 255) - (pigment.hue & 255);
            int distance = r*r + g*g + b*b;
            if (distance < best) {
                best = distance;
                nearest = pigment;
            }
        }
        Integer target = palette.get(nearest);
        return target == null ? rgb : (rgb & 0xFF000000) | scale(target, sourcePeak, nearest.peak);
    }

    private static int peak(int rgb) {
        return Math.max(rgb >> 16, Math.max((rgb >> 8) & 255, rgb & 255));
    }

    private static int scale(int rgb, int value, int base) {
        return Math.min(255, ((rgb >> 16) * value + base / 2) / base) << 16
                | Math.min(255, (((rgb >> 8) & 255) * value + base / 2) / base) << 8
                | Math.min(255, ((rgb & 255) * value + base / 2) / base);
    }

    static Map<Pigment, Integer> load(ResourceProvider resources) {
        var resource = resources.getResource(FILE);
        if (resource.isEmpty()) return Map.of();
        try (Reader reader = resource.get().openAsReader()) {
            var root = StrictJsonParser.parse(reader);
            if (!root.isJsonObject()) throw new IllegalArgumentException("Expected a palette object");
            var result = new EnumMap<Pigment, Integer>(Pigment.class);
            for (var entry : root.getAsJsonObject().entrySet()) {
                var pigment = Pigment.valueOf(entry.getKey().toUpperCase(Locale.ROOT));
                var color = entry.getValue();
                if (!color.isJsonPrimitive() || !color.getAsJsonPrimitive().isString()
                        || !color.getAsString().matches("#[0-9a-fA-F]{6}"))
                    throw new IllegalArgumentException("Expected #RRGGBB for " + entry.getKey());
                result.put(pigment, Integer.parseInt(color.getAsString().substring(1), 16));
            }
            return Map.copyOf(result);
        } catch (IOException | JsonParseException | IllegalArgumentException error) {
            DecayingAftermath.LOGGER.warn("Ignoring invalid blood palette {}", FILE, error);
            return Map.of();
        }
    }
}
