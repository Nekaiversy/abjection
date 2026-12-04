package io.github.safedecimal.decayingaftermath.medical;

/** How many recent portions a character tolerates before a food becomes unappetizing. */
public final class FoodPalatability {
    private FoodPalatability() {}

    public static int portionsBeforeRefusal(String foodId) {
        if (foodId == null) return 3;
        return switch (foodId) {
            case "minecraft:potato", "minecraft:poisonous_potato", "minecraft:rotten_flesh",
                    "minecraft:spider_eye", "minecraft:pufferfish", "minecraft:beef",
                    "minecraft:porkchop", "minecraft:chicken", "minecraft:mutton",
                    "minecraft:rabbit", "minecraft:cod", "minecraft:salmon" -> 1;
            case "minecraft:dried_kelp", "minecraft:beetroot", "minecraft:chorus_fruit" -> 2;
            case "minecraft:apple", "minecraft:carrot", "minecraft:melon_slice",
                    "minecraft:sweet_berries", "minecraft:glow_berries" -> 4;
            case "minecraft:baked_potato" -> 6;
            case "minecraft:cooked_beef", "minecraft:cooked_porkchop", "minecraft:cooked_chicken",
                    "minecraft:cooked_mutton", "minecraft:cooked_rabbit", "minecraft:cooked_cod",
                    "minecraft:cooked_salmon", "minecraft:golden_carrot", "abjection:pemmican",
                    "minecraft:cake", "minecraft:pumpkin_pie", "minecraft:cookie",
                    "minecraft:honey_bottle", "minecraft:golden_apple",
                    "minecraft:enchanted_golden_apple" -> 8;
            case "minecraft:mushroom_stew", "minecraft:rabbit_stew", "minecraft:beetroot_soup" -> 11;
            // Bread, suspicious stew and unknown mod foods retain the original tolerance.
            default -> 3;
        };
    }
}
