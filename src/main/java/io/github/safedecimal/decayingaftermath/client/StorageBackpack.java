package io.github.safedecimal.decayingaftermath.client;

import io.github.safedecimal.decayingaftermath.client.mixin.ContainerScreenAccessor;
import io.github.safedecimal.decayingaftermath.server.ServerBackpackSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;

/** Mask only a complete vanilla 9×3 player grid. Storage rows and the hotbar stay interactive. */
public final class StorageBackpack {
    private StorageBackpack() {}

    static Slot lockedGrid(AbstractContainerMenu menu, Inventory inventory) {
        if (menu == inventory.player.inventoryMenu || !ServerBackpackSystem.locked(inventory.player)) return null;
        Slot origin = null;
        for (Slot s : menu.slots)
            if (s.container == inventory && s.getContainerSlot() == 9) { origin = s; break; }
        if (origin == null) return null;
        int found = 0;
        for (Slot s : menu.slots) {
            int index = s.getContainerSlot() - 9;
            int dx = s.x - origin.x, dy = s.y - origin.y;
            if (s.container == inventory && index >= 0 && index < 27) {
                if (s.isActive() || dx != index % 9 * 18 || dy != index / 9 * 18) return null;
                found |= 1 << index;
            } else if (dx > -18 && dx < 162 && dy > -18 && dy < 54) return null;
        }
        return found == (1 << 27) - 1 ? origin : null;
    }

    public static void extract(AbstractContainerScreen<?> screen, GuiGraphicsExtractor graphics) {
        var client = Minecraft.getInstance();
        if (client.player == null || screen instanceof CanvasContainerScreen<?>
                || screen instanceof CreativeModeInventoryScreen) return;
        var origin = lockedGrid(screen.getMenu(), client.player.getInventory());
        if (origin == null) return;
        var bounds = (ContainerScreenAccessor)screen;
        int x = bounds.decayingAftermath$getLeft() + origin.x - 1;
        int y = bounds.decayingAftermath$getTop() + origin.y - 1;
        var label = Component.translatable("abjection.backpack.equip");
        graphics.fill(x, y, x + 162, y + 54, 0xFFC6C6C6);
        graphics.text(client.font, label, x + (162 - client.font.width(label)) / 2,
                y + (54 - client.font.lineHeight) / 2, 0xFF404040, false);
    }
}
