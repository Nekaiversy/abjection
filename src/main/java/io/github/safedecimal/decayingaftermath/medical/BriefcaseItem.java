package io.github.safedecimal.decayingaftermath.medical;

import io.github.safedecimal.decayingaftermath.server.ServerBriefcases;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;

public final class BriefcaseItem extends Item {
    public BriefcaseItem(Properties properties) { super(properties); }

    @Override public boolean canFitInsideContainerItems() { return false; }

    @Override public InteractionResult use(Level level, Player player, InteractionHand hand) {
        if (player instanceof ServerPlayer server)
            ServerBriefcases.open(server, hand == InteractionHand.MAIN_HAND ? ServerBriefcases.MAIN : ServerBriefcases.OFF);
        return InteractionResult.SUCCESS;
    }
}
