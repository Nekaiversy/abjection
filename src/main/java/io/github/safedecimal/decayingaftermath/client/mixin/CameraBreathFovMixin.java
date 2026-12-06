package io.github.safedecimal.decayingaftermath.client.mixin;

import io.github.safedecimal.decayingaftermath.client.SurvivalVision;
import net.minecraft.client.Camera;
import net.minecraft.client.player.AbstractClientPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Apply the selected breath to the native frame lens, after vanilla's tick-smoothed movement/item lens. */
@Mixin(Camera.class)
public abstract class CameraBreathFovMixin {
    @Inject(method = "calculateFov(F)F", at = @At("RETURN"), cancellable = true)
    private void abjection$breathLens(float partialTick, CallbackInfoReturnable<Float> callback) {
        var camera = (Camera) (Object) this;
        if (!camera.isPanoramicMode() && camera.entity() instanceof AbstractClientPlayer player)
            callback.setReturnValue(SurvivalVision.fieldOfViewModifier(player, callback.getReturnValue(), player.isScoping()));
    }
}
