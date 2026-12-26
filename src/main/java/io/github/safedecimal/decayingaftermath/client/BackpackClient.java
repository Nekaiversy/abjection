package io.github.safedecimal.decayingaftermath.client;

import io.github.safedecimal.decayingaftermath.server.ServerBackpackSystem;
import net.minecraft.client.Minecraft;
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.network.chat.Component;
import io.github.safedecimal.decayingaftermath.medical.BriefcaseItem;

public final class BackpackClient {
    private BackpackClient() {}

    static void register() {
        // Creative can go directly to the item catalog without creating a vanilla InventoryScreen.
        ClientTickEvents.START_CLIENT_TICK.register(client -> {
            var player=client.player;
            if (player==null || client.gui.screen()!=null || player.isSpectator() || !player.isAlive()
                    || !(player.hasInfiniteMaterials() || oldInventory()) || !client.options.keyShift.isDown()
                    || player.containerMenu!=player.inventoryMenu || MedicalClient.blocksInventory(client)) return;
            if (client.options.keyInventory.consumeClick())
                client.gui.setScreen(new FieldInventoryScreen(player));
        });
        ItemTooltipCallback.EVENT.register((stack, context, flags, lines) -> {
            if (!(stack.getItem() instanceof BriefcaseItem)) return;
            lines.add(Component.translatable("abjection.briefcase.hint").withColor(0xB2D7BC));
            var client = Minecraft.getInstance();
            if (client.player != null && (client.player.hasInfiniteMaterials() || oldInventory()))
                lines.add(Component.translatable("abjection.briefcase.shortcut", client.options.keyShift.getTranslatedKeyMessage(),
                        client.options.keyInventory.getTranslatedKeyMessage()).withColor(0xE8C988));
        });
    }

    public static boolean oldInventory() {
        var player = Minecraft.getInstance().player;
        return player != null && player.getAttachedOrElse(ServerBackpackSystem.LEGACY, false);
    }

    static boolean equipped() {
        var player = Minecraft.getInstance().player;
        return player != null && ServerBackpackSystem.hasBackpack(player);
    }
}
