package io.github.safedecimal.decayingaftermath.mixin;

import io.github.safedecimal.decayingaftermath.server.ServerBackpackSystem;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Slot.class)
public abstract class BackpackSlotsMixin {
    @Inject(method={"mayPlace","mayPickup","isActive","isHighlightable"}, at=@At("HEAD"), cancellable=true)
    private void abjection$lockStorage(CallbackInfoReturnable<Boolean> result) {
        Slot slot = (Slot)(Object)this;
        if (slot.container instanceof Inventory inv && slot.getContainerSlot() >= 9 && slot.getContainerSlot() < 36
                && ServerBackpackSystem.locked(inv.player)) result.setReturnValue(false);
    }

    @Mixin(Inventory.class)
    public abstract static class Pickup {
        @Inject(method={"getFreeSlot","getSlotWithRemainingSpace"}, at=@At("RETURN"), cancellable=true)
        private void abjection$limitPickup(CallbackInfoReturnable<Integer> result) {
            int index = result.getReturnValueI();
            if (index >= 9 && index < 36 && ServerBackpackSystem.locked(((Inventory)(Object)this).player))
                result.setReturnValue(-1);
        }
    }
}
