package io.github.safedecimal.decayingaftermath.blooda;

import io.github.safedecimal.decayingaftermath.medical.BleedProfile;
import io.github.safedecimal.decayingaftermath.medical.BodySnapshot;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.LivingEntity;

/** Server-side pigment and client-side shades. Only the original RGB travels over the wire. */
final class BloodColor {
    static final int DEFAULT = 0x8D1623;
    static final int SLIME = 0x65AC3B;
    private static final int ARTERIAL = 0xBE231D, VENOUS = 0x5C1029;

    private BloodColor() {}

    static int player(BodySnapshot body, BleedProfile flow) {
        // Use the same flow contributions as BleedProfile.flow() for a mixed wound.
        double capillary = .55 * flow.capillary(), venous = flow.venous(), arterial = 1.6 * flow.arterial();
        double slow = capillary + venous;
        int base = slow > 0 ? mix(DEFAULT, VENOUS, venous / slow) : DEFAULT;
        if (arterial > 0) base = mix(base, ARTERIAL, arterial / (slow + arterial));
        var s = body.survival();
        return tint(base, body.oxygen(), s.hydration(), s.iron(), s.hemoglobin());
    }

    static int mob(LivingEntity mob, int stream) {
        var type = BuiltInRegistries.ENTITY_TYPE.getKey(mob.getType());
        double air = Math.clamp((double) mob.getAirSupply() / Math.max(1, mob.getMaxAirSupply()), 0, 1);
        double hydration = mob.isInWater() ? 1 : mob.isOnFire() ? .55 : .9;
        return mob(type, stream, air, hydration);
    }

    // Only flesh reaches this path. Custom namespaces never inherit a vanilla mob's special hue.
    static int mob(Identifier type, int stream, double air, double hydration) {
        int pigment = switch (type.getNamespace().equals("minecraft") ? type.getPath() : "") {
            case "creeper" -> 0x4DCE27;
            case "allay" -> 0x76DBFF;
            case "warden" -> 0x102E67;
            case "zombie", "zombie_villager", "giant", "zombie_horse" -> 0x20562A;
            case "husk", "camel_husk" -> 0x4A6125;
            case "drowned", "zombie_nautilus" -> 0x186552;
            case "zombified_piglin", "zoglin" -> 0x405823;
            case "enderman", "endermite", "ender_dragon" -> 0x9832CD;
            case "spider", "cave_spider", "silverfish" -> 0x509E86;
            case "guardian", "elder_guardian" -> 0x178586;
            case "phantom", "vex", "frostbite" -> 0x5486D8;
            case "ghast", "happy_ghast" -> 0xCBB8EF;
            case "witch", "evoker", "illusioner" -> 0x883380;
            case "pillager", "vindicator", "ravager" -> 0x73172C;
            case "piglin", "piglin_brute", "hoglin", "strider" -> 0xAC301C;
            case "chicken", "parrot", "bat", "bee" -> 0xA31D24;
            case "cow", "mooshroom", "sheep", "goat", "camel", "yak" -> 0x861725;
            case "pig", "armadillo", "rabbit", "capybara" -> 0xA6222D;
            case "wolf", "cat", "fox", "ocelot", "panda", "polar_bear" -> 0x8B1928;
            case "axolotl", "frog", "tadpole", "turtle", "cod", "salmon", "tropical_fish",
                 "pufferfish", "dolphin", "squid", "glow_squid", "nautilus" -> 0x952032;
            case "horse", "donkey", "mule", "llama", "trader_llama" -> 0x811020;
            default -> DEFAULT;
        };
        if (redPigment(pigment)) {
            int base = switch (stream) {
                case BloodDelta.ARTERY -> mix(pigment, ARTERIAL, .8);
                case BloodDelta.VEIN -> mix(pigment, VENOUS, .8);
                default -> pigment;
            };
            return tint(base, air, hydration, 1, 1);
        }
        int base = switch (stream) {
            case BloodDelta.ARTERY -> brighten(pigment, .23);
            case BloodDelta.VEIN -> mix(pigment, 0, .24);
            default -> pigment;
        };
        return mix(base, 0, .39 * (1 - air) + .17 * (1 - hydration));
    }

    // Marks may blend several species. Shade the actual mixed RGB without sending extra metadata.
    private static boolean redPigment(int rgb) {
        int red = (rgb >>> 16) & 255;
        return red > 1.6 * Math.max((rgb >>> 8) & 255, rgb & 255);
    }

    private static int brighten(int rgb, double amount) {
        // Lift brightness along the original hue, adding a small white reflection near saturation.
        int peak = Math.max((rgb >>> 16) & 255, Math.max((rgb >>> 8) & 255, rgb & 255));
        double scale = 255. / Math.max(1, peak);
        int bright = (int)Math.round(((rgb >>> 16) & 255) * scale) << 16
                | (int)Math.round(((rgb >>> 8) & 255) * scale) << 8 | (int)Math.round((rgb & 255) * scale);
        return mix(rgb, mix(bright, 0xFFFFFF, .24), amount);
    }

    private static int tint(int base, double oxygen, double hydration, double iron, double hemoglobin) {
        // Less oxygen deepens the red. Less pigment softens saturation, dehydration darkens it.
        int red = mix(base, 0x370D19, .63 * (1 - oxygen));
        int diluted = mix(red, 0xAB5148, .28 * (1 - hemoglobin) + .08 * (1 - iron));
        return mix(diluted, 0x260A10, .24 * (1 - hydration));
    }

    static int aged(int rgb,long age) {
        double dry = Math.clamp(age / 360., 0, 1);
        return redPigment(rgb) ? mix(rgb, 0x260F0C, .83 * dry) : mix(rgb, 0, .59 * dry);
    }

    // Thin film, bulk liquid and dense pockets share the same source pigment.
    record Shades(int film, int body, int deep) {}

    static Shades shades(int rgb, long age, int alpha) {
        int body = aged(rgb, age);
        int a = alpha << 24;
        if (!redPigment(rgb)) {
            int film = brighten(body, .38 - .23 * Math.clamp(age / 360., 0, 1));
            return new Shades(a | film, a | body, a | mix(body, 0, .42));
        }
        int edge = mix(0xF73D26, 0x8D381C, age / 360.);
        return new Shades(a | mix(body, edge, .40), a | body, a | mix(body, 0x200413, .52));
    }

    static int deposit(int rgb, int id) {
        // A persistent mark keeps its tint across camera motion, merges and later joins.
        int sample = (id * 0x9E3779B9) >>> 28;
        return vary(rgb, sample / 15.);
    }

    static int vary(int rgb, double thickness) {
        if (!redPigment(rgb)) {
            return thickness < .5 ? brighten(rgb, (.5 - thickness) * .36)
                    : mix(rgb, 0, (thickness - .5) * .42);
        }
        return thickness < .5 ? mix(rgb, 0xE92E1C, (.5 - thickness) * .46)
                : mix(rgb, 0x35081D, (thickness - .5) * .62);
    }

    static int mix(int a, int b, double fractionOfB) {
        double t = Math.clamp(fractionOfB, 0, 1);
        return channel(a >> 16, b >> 16, t) << 16 | channel(a >> 8, b >> 8, t) << 8 | channel(a, b, t);
    }

    private static int channel(int a, int b, double t) {
        return (int) Math.round((a & 255) * (1 - t) + (b & 255) * t);
    }
}
