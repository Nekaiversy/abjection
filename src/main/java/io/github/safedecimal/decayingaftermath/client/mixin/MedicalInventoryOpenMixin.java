package io.github.safedecimal.decayingaftermath.client.mixin;

import io.github.safedecimal.decayingaftermath.client.MedicalClient;
import io.github.safedecimal.decayingaftermath.client.MedicalInventoryScreen;
import io.github.safedecimal.decayingaftermath.client.BackpackClient;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(Gui.class)
public abstract class MedicalInventoryOpenMixin {
    @Shadow @Final private Minecraft minecraft;

    @ModifyVariable(method = "setScreen(Lnet/minecraft/client/gui/screens/Screen;)V", at = @At("HEAD"), argsOnly = true)
    private Screen decayingAftermath$chooseInventory(Screen incoming) {
        if ((incoming instanceof InventoryScreen || incoming instanceof MedicalInventoryScreen
                || incoming instanceof CreativeModeInventoryScreen
                || incoming instanceof io.github.safedecimal.decayingaftermath.client.FieldInventoryScreen)
                && MedicalClient.blocksInventory(minecraft)) return null;
        var player = minecraft.player;
        // Sneak + inventory also gives creative players access to the wearable mounts.
        if (player != null && !player.isSpectator() && minecraft.options.keyShift.isDown()
                && (incoming instanceof InventoryScreen || incoming instanceof CreativeModeInventoryScreen)) {
            player.containerMenu=player.inventoryMenu;
            return new io.github.safedecimal.decayingaftermath.client.FieldInventoryScreen(player);
        }
        // Let Gui.setScreen initialize the replacement itself, without re-entering it from AFTER_INIT.
        if (incoming != null && incoming.getClass() == InventoryScreen.class
                && player != null && !player.hasInfiniteMaterials()) {
            return BackpackClient.oldInventory() ? new MedicalInventoryScreen(player)
                    : new io.github.safedecimal.decayingaftermath.client.FieldInventoryScreen(player);
        }
        return incoming;
    }
}
