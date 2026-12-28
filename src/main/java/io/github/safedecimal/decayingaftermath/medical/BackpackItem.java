package io.github.safedecimal.decayingaftermath.medical;

import io.github.safedecimal.decayingaftermath.server.ServerBackpackSystem;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/** A wearable storage item. It is carried on the back by Abjection and never occupies an armor slot. */
public final class BackpackItem extends Item {
    public BackpackItem(Properties properties) {
        super(properties);
    }

    @Override public boolean canFitInsideContainerItems() { return false; }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (level.isClientSide() && !ServerBackpackSystem.hasBackpack(player)) return InteractionResult.SUCCESS;
        if (!level.isClientSide() && player instanceof net.minecraft.server.level.ServerPlayer server
                && ServerBackpackSystem.equip(server, stack)) {
            return InteractionResult.SUCCESS;
        }
        return InteractionResult.PASS;
    }
}
