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
}
