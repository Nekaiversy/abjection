package io.github.safedecimal.decayingaftermath.client.mixin;

import io.github.safedecimal.decayingaftermath.client.BackpackClient;
import io.github.safedecimal.decayingaftermath.client.Hotbar3dRenderer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.Hud;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Removes vanilla hearts and hunger bar from the hotbar; shifts armor and air bubbles down cleanly. */
@Mixin(Hud.class)
public abstract class ConditionHeartsMixin {
    @Inject(method="extractItemHotbar", at=@At("HEAD"), cancellable=true)
    private void abjection$rocks(GuiGraphicsExtractor g, CallbackInfo ci) {
        var client=Minecraft.getInstance();
        if (client.player==null || client.player.hasInfiniteMaterials() || BackpackClient.oldInventory()) return;
        if (!(client.gui.screen() instanceof io.github.safedecimal.decayingaftermath.client.MedicalInventoryScreen))
            Hotbar3dRenderer.draw(g,g.guiWidth()/2,g.guiHeight()-9,20,-1,-1);
        ci.cancel();
    }
    @Inject(method = "extractHearts", at = @At("HEAD"), cancellable = true)
    private void abjection$hideHearts(GuiGraphicsExtractor graphics, Player player,
            int left, int top, int rowHeight, int regenerationIndex, float maxHealth,
            int currentHealth, int displayedHealth, int absorption, boolean vanillaBlink,
            CallbackInfo ci) {
        ci.cancel();
    }

    @ModifyVariable(method = "extractArmor", at = @At("HEAD"), ordinal = 0, argsOnly = true)
    private static int abjection$alignArmorWithoutHearts(int top) {
        return top + 10;
    }

    @Inject(method = "extractFood", at = @At("HEAD"), cancellable = true)
    private void abjection$hideFoodBar(GuiGraphicsExtractor graphics, Player player, int y, int x, CallbackInfo ci) {
        ci.cancel();
    }

    @ModifyVariable(method = "extractAirBubbles", at = @At("HEAD"), ordinal = 1, argsOnly = true)
    private int abjection$alignAirWithoutFoodBar(int y, GuiGraphicsExtractor graphics, Player player, int vehicleMaxHealth) {
        return vehicleMaxHealth == 0 ? y + 10 : y;
    }
}
