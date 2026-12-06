package io.github.safedecimal.decayingaftermath.medical;

import java.util.ArrayDeque;
import java.util.List;

public final class FoodAppetite {
    public static final String REFUSAL_THOUGHT = "abjection.thought.food_repetition";
    // Keep enough meals for even the most appetizing dishes to eventually become repetitive.
    public static final int HISTORY_SIZE = FoodPalatability.MAX_PORTIONS + 1;
    static final int MEMORY_TICKS = 15 * 60 * 20;
    public record Meal(String food, long tick) {}

    private final ArrayDeque<Meal> recent = new ArrayDeque<>();

    public boolean refuses(String food, long now, float nutrition) {
        return refuses(food, now, nutrition, FoodPalatability.portionsBeforeRefusal(food));
    }

    public boolean refuses(String food, long now, float nutrition, int portionLimit) {
        prune(now);
        if (nutrition <= .30f) return false;
        int portions = Math.clamp(portionLimit, 1, FoodPalatability.MAX_PORTIONS);
        int repeats = 0;
        for (Meal meal : recent) {
            if (meal.food().equals(food) && ++repeats >= portions) return true;
        }
        return false;
    }

    public void ate(String food, long now) {
        prune(now);
        if (recent.size() == HISTORY_SIZE) recent.removeFirst();
        recent.addLast(new Meal(food, now));
    }

    public List<Meal> history(long now) {
        prune(now);
        return List.copyOf(recent);
    }

    private void prune(long now) {
        recent.removeIf(meal -> meal.tick() > now || now - meal.tick() >= MEMORY_TICKS);
    }
}
