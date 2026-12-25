package io.github.safedecimal.decayingaftermath.client;

import io.github.safedecimal.decayingaftermath.server.ServerBackpackSystem;
import net.minecraft.client.Minecraft;

public final class BackpackClient {
    private BackpackClient() {}

    public static boolean oldInventory() {
        var player = Minecraft.getInstance().player;
        return player != null && player.getAttachedOrElse(ServerBackpackSystem.LEGACY, false);
    }

    static boolean equipped() {
        var player = Minecraft.getInstance().player;
        return player != null && ServerBackpackSystem.hasBackpack(player);
    }
}
