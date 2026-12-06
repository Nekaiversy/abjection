package io.github.safedecimal.decayingaftermath.medical;

import java.util.Locale;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.food.Foods;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class FoodPalatabilityTest {
    @Test void everyNativeFoodHasAnExplicitRatingIndependentOfFallbackNutrition() {
        int foods = 0;
        // Inspect field metadata without initializing native item/component registries.
        for (var field : Foods.class.getFields()) {
            if (field.getType() != FoodProperties.class) continue;
            String id = "minecraft:" + field.getName().toLowerCase(Locale.ROOT);
            int sparse = FoodPalatability.portionsBeforeRefusal(id, 0, 0);
            int rich = FoodPalatability.portionsBeforeRefusal(id, 20, 20);
            assertEquals(sparse, rich, id + " must have an explicit native rating");
            assertTrue(sparse >= 1 && sparse <= FoodPalatability.MAX_PORTIONS, id);
            foods++;
        }
        assertEquals(40, foods);
        assertTrue(FoodAppetite.HISTORY_SIZE > FoodPalatability.MAX_PORTIONS);
    }

    @Test void cakePemmicanAndPreviouslyOverlookedNativeFoodsHaveRatings() {
        assertEquals(8, FoodPalatability.portionsBeforeRefusal("minecraft:cake"));
        assertEquals(8, FoodPalatability.portionsBeforeRefusal("abjection:pemmican"));
        assertEquals(1, FoodPalatability.portionsBeforeRefusal("minecraft:tropical_fish"));
        assertEquals(3, FoodPalatability.portionsBeforeRefusal("minecraft:bread"));
        assertEquals(3, FoodPalatability.portionsBeforeRefusal("minecraft:suspicious_stew"));
        for (String food : new String[] {"golden_apple", "enchanted_golden_apple", "honey_bottle"}) {
            assertEquals(8, FoodPalatability.portionsBeforeRefusal("minecraft:" + food), food);
        }
        assertEquals(2, FoodPalatability.portionsBeforeRefusal("minecraft:chorus_fruit"));
    }

    @Test void unfamiliarModFoodsFollowTheirPreparationAndIngredients() {
        assertEquals(1, FoodPalatability.portionsBeforeRefusal("example:raw_venison"));
        assertEquals(1, FoodPalatability.portionsBeforeRefusal("example:spoiled_vegetable_soup"));
        assertEquals(11, FoodPalatability.portionsBeforeRefusal("example:tomato_soup"));
        assertEquals(10, FoodPalatability.portionsBeforeRefusal("example:cheese_sandwich"));
        assertEquals(8, FoodPalatability.portionsBeforeRefusal("example:grilled_venison"));
        assertEquals(8, FoodPalatability.portionsBeforeRefusal("example:chocolate_cookie"));
        assertEquals(4, FoodPalatability.portionsBeforeRefusal("example:pear"));
        assertEquals(2, FoodPalatability.portionsBeforeRefusal("example:dried_mushroom"));
    }

    @Test void wholeWordMatchingAvoidsConfusingFruitWithRawFoodOrVanillaIdentity() {
        assertEquals(4, FoodPalatability.portionsBeforeRefusal("example:strawberry"));
        assertEquals(4, FoodPalatability.portionsBeforeRefusal("example:strawberry_slice"));
        assertEquals(3, FoodPalatability.portionsBeforeRefusal("example:potato"));
        assertEquals(1, FoodPalatability.portionsBeforeRefusal("minecraft:potato"));
    }

    @Test void unrecognizedNamesUseActualFoodComponentsInsteadOfOneFixedLimit() {
        String food = "example:unfamiliar_ration";
        int sparse = FoodPalatability.portionsBeforeRefusal(food, 1, 0);
        int rich = FoodPalatability.portionsBeforeRefusal(food, 12, 10);
        assertTrue(rich > sparse);
        assertTrue(rich <= FoodPalatability.MAX_PORTIONS);
        assertEquals(3, FoodPalatability.portionsBeforeRefusal(food));
        assertEquals(3, FoodPalatability.portionsBeforeRefusal(null));
    }

    @Test void malformedFoodMetadataCannotCreateUnboundedOrInvalidLimits() {
        for (float saturation : new float[] {-10, Float.NaN, Float.NEGATIVE_INFINITY, Float.POSITIVE_INFINITY, Float.MAX_VALUE}) {
            for (int nutrition : new int[] {Integer.MIN_VALUE, 0, Integer.MAX_VALUE}) {
                int limit = FoodPalatability.portionsBeforeRefusal("example:unfamiliar_ration", nutrition, saturation);
                assertTrue(limit >= 1 && limit <= FoodPalatability.MAX_PORTIONS);
            }
        }
    }
}
