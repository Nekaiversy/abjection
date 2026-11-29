package io.github.safedecimal.decayingaftermath.medical;

import io.github.safedecimal.decayingaftermath.network.MedicalNetwork;
import io.github.safedecimal.decayingaftermath.server.ServerMedicalSystem;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.Level;

import java.util.function.Consumer;

/** Field pharmaceutical notes found in chests: right-click to learn a locked chemical recipe. */
public final class ChemNotesItem extends Item {
    public ChemNotesItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (player instanceof ServerPlayer server) {
            if (!ServerMedicalSystem.canAct(server)) return InteractionResult.FAIL;
            BodyModel body = ServerMedicalSystem.get(server);
            int nextIdx = ChemicalRecipeBook.nextLockedIndex(
                    body.discoveredChemRecipes(), server.getRandom().nextLong());
            if (nextIdx < 0) {
                MedicalNetwork.thought(server, "Я уже изучил все химические рецепты из этих записей.");
                return InteractionResult.FAIL;
            }
            body.unlockChemRecipe(nextIdx);
            var recipe = ChemicalRecipeBook.RECIPES.get(nextIdx);
            MedicalNetwork.sync(server, body.snapshot());
            MedicalNetwork.thought(server, "Изучен рецепт: " + recipe.titleRu() + " (" + recipe.formulaText() + ")");
            server.playSound(SoundEvents.BOOK_PAGE_TURN, 0.9f, 1.0f);
            if (!server.getAbilities().instabuild) stack.shrink(1);
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display,
            Consumer<Component> tooltip, TooltipFlag flag) {
        super.appendHoverText(stack, context, display, tooltip, flag);
        tooltip.accept(Component.literal("§7ПКМ: изучить неизвестный химический рецепт"));
    }
}
