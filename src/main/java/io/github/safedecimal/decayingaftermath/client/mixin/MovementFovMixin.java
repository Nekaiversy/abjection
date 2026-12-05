package io.github.safedecimal.decayingaftermath.client.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.client.player.AbstractClientPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Suppress only the movement-speed lens factor, leaving flight and item zoom intact. */
@Mixin(AbstractClientPlayer.class)
public abstract class MovementFovMixin {
    @ModifyExpressionValue(method = "getFieldOfViewModifier(ZF)F", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/player/AbstractClientPlayer;getAttributeValue(Lnet/minecraft/core/Holder;)D"))
    private double abjection$stableMovementFov(double movementSpeed) {
        // Vanilla divides this value by walking speed. A neutral ratio affects this lens
        // calculation only; sprint, potion and injury attributes still govern actual movement.
        return ((AbstractClientPlayer)(Object)this).getAbilities().getWalkingSpeed();
    }

}
