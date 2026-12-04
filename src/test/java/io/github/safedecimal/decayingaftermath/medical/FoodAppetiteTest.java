package io.github.safedecimal.decayingaftermath.medical;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class FoodAppetiteTest {
    private static final String BREAD = "minecraft:bread";
    private final FoodAppetite appetite = new FoodAppetite();

    @Test void fourthPortionIsRefusedWithoutBlockingVarietyOrUrgentHunger() {
        appetite.ate(BREAD, 100);
        appetite.ate("minecraft:carrot", 101);
        appetite.ate(BREAD, 102);
        assertFalse(appetite.refuses(BREAD, 103, .60f));
        appetite.ate(BREAD, 104);

        assertTrue(appetite.refuses(BREAD, 105, .60f));
        assertFalse(appetite.refuses(BREAD, 105, .30f));
        assertFalse(appetite.refuses("example:bread", 105, .60f));
        assertEquals(4, appetite.history(105).size());
    }

    @Test void newMealsAndTimeBothClearAversion() {
        for (int meal = 0; meal < 3; meal++) appetite.ate(BREAD, meal);
        assertTrue(appetite.refuses(BREAD, FoodAppetite.MEMORY_TICKS - 1, .70f));
        assertFalse(appetite.refuses(BREAD, FoodAppetite.MEMORY_TICKS, .70f));
        appetite.ate(BREAD, FoodAppetite.MEMORY_TICKS);
        assertTrue(appetite.refuses(BREAD, FoodAppetite.MEMORY_TICKS, .70f));
        for (int meal = 0; meal < FoodAppetite.HISTORY_SIZE; meal++) {
            appetite.ate("example:meal_" + meal, FoodAppetite.MEMORY_TICKS);
        }
        assertFalse(appetite.refuses(BREAD, FoodAppetite.MEMORY_TICKS, .70f));
        assertEquals(FoodAppetite.HISTORY_SIZE, appetite.history(FoodAppetite.MEMORY_TICKS).size());
    }

    @Test void soupsAllowTheFirstPortionAndTenRepeatsBeforeRefusal() {
        for (String soup : new String[] {"minecraft:mushroom_stew", "minecraft:rabbit_stew", "minecraft:beetroot_soup"}) {
            FoodAppetite meals = new FoodAppetite();
            for (int portion = 0; portion < 11; portion++) {
                assertFalse(meals.refuses(soup, 100 + portion, .70f), soup + " portion " + (portion + 1));
                meals.ate(soup, 100 + portion);
            }
            assertTrue(meals.refuses(soup, 111, .70f), soup + " twelfth portion");
        }
    }

    @Test void rawPotatoIsRefusedAfterOnePortionWhileBakedPotatoRemainsAppetizing() {
        String raw = "minecraft:potato", baked = "minecraft:baked_potato";
        assertFalse(appetite.refuses(raw, 100, .70f));
        appetite.ate(raw, 100);
        assertTrue(appetite.refuses(raw, 101, .70f));
        for (int portion = 0; portion < 6; portion++) {
            assertFalse(appetite.refuses(baked, 101 + portion, .70f));
            appetite.ate(baked, 101 + portion);
        }
        assertTrue(appetite.refuses(baked, 107, .70f));
        assertTrue(appetite.refuses(raw, 107, .70f));
    }

    @Test void cookingMeatAndFishAllowsMoreRepeatsWithoutSharingTheirRawHistory() {
        for (String food : new String[] {"beef", "porkchop", "chicken", "mutton", "rabbit", "cod", "salmon"}) {
            FoodAppetite meals = new FoodAppetite();
            String raw = "minecraft:" + food, cooked = "minecraft:cooked_" + food;
            assertFalse(meals.refuses(raw, 100, .70f));
            meals.ate(raw, 100);
            assertTrue(meals.refuses(raw, 101, .70f));
            for (int portion = 0; portion < 8; portion++) {
                assertFalse(meals.refuses(cooked, 101 + portion, .70f), cooked + " portion " + (portion + 1));
                meals.ate(cooked, 101 + portion);
            }
            assertTrue(meals.refuses(cooked, 109, .70f));
            assertTrue(meals.refuses(raw, 109, .70f));
        }
    }

    @Test void unfamiliarNamespacesDoNotInheritExactVanillaFoodRatings() {
        for (String food : new String[] {"example:potato", "example:bread", "example:unknown_food"}) {
            FoodAppetite meals = new FoodAppetite();
            for (int portion = 0; portion < 3; portion++) {
                assertFalse(meals.refuses(food, 100 + portion, .70f));
                meals.ate(food, 100 + portion);
            }
            assertTrue(meals.refuses(food, 103, .70f), food);
        }
    }

    @Test void moddedFoodUsesItsResolvedAppetiteLimitAndKeepsSeparateHistory() {
        String rich = "example:unfamiliar_food", soup = "example:mushroom_stew";
        int richLimit = FoodPalatability.portionsBeforeRefusal(rich, 8, 8);
        for (int portion = 0; portion < richLimit; portion++) {
            assertFalse(appetite.refuses(rich, 100 + portion, .70f, richLimit));
            appetite.ate(rich, 100 + portion);
        }
        assertTrue(appetite.refuses(rich, 120, .70f, richLimit));
        assertFalse(appetite.refuses(rich, 120, .30f, richLimit));
        assertFalse(appetite.refuses("other:unfamiliar_food", 120, .70f, richLimit));

        FoodAppetite soups = new FoodAppetite();
        for (int portion = 0; portion < 11; portion++) {
            assertFalse(soups.refuses(soup, 100 + portion, .70f));
            soups.ate(soup, 100 + portion);
        }
        assertTrue(soups.refuses(soup, 120, .70f));
    }

    @Test void formerlyAlwaysEdibleFoodsAlsoDevelopAversion() {
        for (String food : new String[] {"minecraft:golden_apple", "minecraft:enchanted_golden_apple",
                "minecraft:honey_bottle", "minecraft:chorus_fruit", "minecraft:suspicious_stew"}) {
            FoodAppetite meals = new FoodAppetite();
            int limit = FoodPalatability.portionsBeforeRefusal(food);
            for (int portion = 0; portion < limit; portion++) {
                assertFalse(meals.refuses(food, 100 + portion, .70f));
                meals.ate(food, 100 + portion);
            }
            assertTrue(meals.refuses(food, 120, .70f), food);
            assertFalse(meals.refuses(food, 120, .30f), food);
        }
    }

    @Test void urgentHungerOverridesEvenUnappetizingFoodAtTheBoundary() {
        String potato = "minecraft:potato";
        appetite.ate(potato, 100);
        assertTrue(appetite.refuses(potato, 101, Math.nextUp(.30f)));
        assertFalse(appetite.refuses(potato, 101, .30f));
        assertFalse(appetite.refuses(potato, 101, .10f));
    }

    @Test void replayingSavedHistoryRetainsMoreThanSixMealsAndSoupAversion() {
        String soup = "minecraft:mushroom_stew";
        for (int portion = 0; portion < 11; portion++) appetite.ate(soup, 100 + portion);
        appetite.ate("minecraft:carrot", 111);
        var saved = appetite.history(112);
        assertEquals(12, saved.size());

        FoodAppetite restored = new FoodAppetite();
        for (var meal : saved) restored.ate(meal.food(), meal.tick());
        assertEquals(saved, restored.history(112));
        assertTrue(restored.refuses(soup, 112, .70f));
        assertFalse(restored.refuses("minecraft:carrot", 112, .70f));
    }

    @Test void aversionExpiresExactlyAtTheMemoryLimitAndRejectsFutureHistory() {
        String potato = "minecraft:potato";
        appetite.ate(potato, 100);
        assertTrue(appetite.refuses(potato, 100 + FoodAppetite.MEMORY_TICKS - 1, .70f));
        assertFalse(appetite.refuses(potato, 100 + FoodAppetite.MEMORY_TICKS, .70f));
        assertTrue(appetite.history(100 + FoodAppetite.MEMORY_TICKS).isEmpty());

        appetite.ate(potato, 200 + FoodAppetite.MEMORY_TICKS);
        assertFalse(appetite.refuses(potato, 199 + FoodAppetite.MEMORY_TICKS, .70f));
        assertTrue(appetite.history(199 + FoodAppetite.MEMORY_TICKS).isEmpty());
    }
}
