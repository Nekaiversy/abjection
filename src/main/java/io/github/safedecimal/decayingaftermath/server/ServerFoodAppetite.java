package io.github.safedecimal.decayingaftermath.server;

import io.github.safedecimal.decayingaftermath.medical.FoodAppetite;
import io.github.safedecimal.decayingaftermath.medical.FoodPalatability;
import io.github.safedecimal.decayingaftermath.network.MedicalNetwork;
import java.util.Map;
import com.google.common.collect.MapMaker;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

public final class ServerFoodAppetite {
    private static final Map<ServerPlayer, State> PLAYERS = new MapMaker().weakKeys().makeMap();

    private ServerFoodAppetite() {}

    public static boolean refuses(ServerPlayer player, Item food) {
        String foodId = id(food);
        return refuses(player, foodId, FoodPalatability.portionsBeforeRefusal(foodId));
    }

    public static boolean refuses(ServerPlayer player, ItemStack stack) {
        var food = stack.get(DataComponents.FOOD);
        if (food == null) return false;
        String foodId = id(stack.getItem());
        return refuses(player, foodId,
                FoodPalatability.portionsBeforeRefusal(foodId, food.nutrition(), food.saturation()));
    }

    private static boolean refuses(ServerPlayer player, String foodId, int portions) {
        if (player.isCreative() || player.isSpectator() || ServerAftermathSystem.active(player)) return false;
        State state = state(player);
        long now = clock(player);
        if (!state.appetite.refuses(foodId, now, ServerMedicalSystem.get(player).survival().nutrition(), portions)) return false;
        if (now >= state.nextNotice) {
            state.nextNotice = now + 100;
            MedicalNetwork.thought(player, FoodAppetite.REFUSAL_THOUGHT);
        }
        return true;
    }

    public static void ate(ServerPlayer player, Item food) {
        if (!player.isCreative() && !player.isSpectator() && !ServerAftermathSystem.active(player)) state(player).appetite.ate(id(food), clock(player));
    }

    static void copy(ServerPlayer oldPlayer, ServerPlayer newPlayer) {
        State state = PLAYERS.remove(oldPlayer);
        if (state != null) PLAYERS.put(newPlayer, state);
    }

    static void save(ServerPlayer player, ValueOutput body) {
        State state = PLAYERS.get(player);
        if (state == null) return;
        var history = state.appetite.history(clock(player));
        if (history.isEmpty()) return;
        ValueOutput node = body.child("recent_food");
        for (int index = 0; index < history.size(); index++) {
            var meal = history.get(index);
            ValueOutput entry = node.child("meal_" + index);
            entry.putString("item", meal.food());
            entry.putLong("tick", meal.tick());
        }
    }

    static void load(ServerPlayer player, ValueInput body) {
        PLAYERS.remove(player);
        body.child("recent_food").ifPresent(node -> {
            var appetite = state(player).appetite;
            for (int index = 0; index < FoodAppetite.HISTORY_SIZE; index++) {
                var entry = node.childOrEmpty("meal_" + index);
                String food = entry.getStringOr("item", "");
                long tick = entry.getLongOr("tick", -1);
                if (!food.isEmpty() && tick >= 0) appetite.ate(food, tick);
            }
        });
    }

    private static String id(Item food) { return BuiltInRegistries.ITEM.getKey(food).toString(); }
    private static long clock(ServerPlayer player) { return player.level().getGameTime(); }
    private static State state(ServerPlayer player) { return PLAYERS.computeIfAbsent(player, ignored -> new State()); }

    private static final class State {
        private final FoodAppetite appetite = new FoodAppetite();
        private long nextNotice;
    }
}
