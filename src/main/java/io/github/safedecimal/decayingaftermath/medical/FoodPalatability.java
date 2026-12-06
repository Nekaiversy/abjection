package io.github.safedecimal.decayingaftermath.medical;

import java.util.Locale;
import java.util.Set;

/** How many recent portions a character tolerates before a food becomes unappetizing. */
public final class FoodPalatability {
    public static final int MAX_PORTIONS = 11;

    private FoodPalatability() {}

    public static int portionsBeforeRefusal(String foodId) {
        return portionsBeforeRefusal(foodId, 2, 0);
    }

    public static int portionsBeforeRefusal(String foodId, int nutrition, float saturation) {
        if (foodId == null) return inferredPortions("", nutrition, saturation);
        int known = switch (foodId) {
            case "minecraft:potato", "minecraft:poisonous_potato", "minecraft:rotten_flesh",
                    "minecraft:spider_eye", "minecraft:pufferfish", "minecraft:beef",
                    "minecraft:porkchop", "minecraft:chicken", "minecraft:mutton",
                    "minecraft:rabbit", "minecraft:cod", "minecraft:salmon", "minecraft:tropical_fish" -> 1;
            case "minecraft:dried_kelp", "minecraft:beetroot", "minecraft:chorus_fruit" -> 2;
            case "minecraft:bread", "minecraft:suspicious_stew" -> 3;
            case "minecraft:apple", "minecraft:carrot", "minecraft:melon_slice",
                    "minecraft:sweet_berries", "minecraft:glow_berries" -> 4;
            case "minecraft:baked_potato" -> 6;
            case "minecraft:cooked_beef", "minecraft:cooked_porkchop", "minecraft:cooked_chicken",
                    "minecraft:cooked_mutton", "minecraft:cooked_rabbit", "minecraft:cooked_cod",
                    "minecraft:cooked_salmon", "minecraft:golden_carrot", "abjection:pemmican",
                    "minecraft:cake", "minecraft:pumpkin_pie", "minecraft:cookie",
                    "minecraft:honey_bottle", "minecraft:golden_apple",
                    "minecraft:enchanted_golden_apple" -> 8;
            case "minecraft:mushroom_stew", "minecraft:rabbit_stew", "minecraft:beetroot_soup" -> MAX_PORTIONS;
            default -> 0;
        };
        if (known != 0) return known;
        String path = foodId.substring(foodId.indexOf(':') + 1).toLowerCase(Locale.ROOT);
        return inferredPortions(path, nutrition, saturation);
    }

    private static int inferredPortions(String path, int nutrition, float saturation) {
        Set<String> words = Set.copyOf(java.util.Arrays.asList(path.split("[/_\\-]+")));
        // Match whole words: strawberry, for example, is not raw food.
        if (hasAny(words, "raw", "rotten", "spoiled", "poisonous", "poisoned", "moldy")) return 1;
        if (hasAny(words, "soup", "stew", "broth", "ramen")) return MAX_PORTIONS;
        if (hasAny(words, "sandwich", "burger", "pizza", "pasta", "curry", "taco", "burrito",
                "dumpling", "omelette", "meal", "feast")) return 10;
        if (hasAny(words, "cake", "pie", "cookie", "biscuit", "chocolate", "pudding", "candy",
                "honey", "sweet", "dessert", "jam")) return 8;
        if (hasAny(words, "cooked", "baked", "roasted", "grilled", "smoked", "fried", "salad")) return 8;
        if (hasAny(words, "dried", "kelp")) return 2;
        if (hasAny(words, "apple", "carrot", "melon", "berries", "berry", "strawberry", "fruit",
                "pear", "peach", "orange", "banana", "grape")) return 4;

        // Food components provide a bounded estimate even when a mod uses an unfamiliar name.
        int food = Math.clamp(nutrition, 0, 20);
        float filling = Float.isFinite(saturation) ? Math.clamp(saturation, 0, 20) : 0;
        return Math.clamp(2 + food / 2 + Math.round(filling / 4), 2, 9);
    }

    private static boolean hasAny(Set<String> words, String... candidates) {
        for (String candidate : candidates) if (words.contains(candidate)) return true;
        return false;
    }
}
