package io.github.safedecimal.decayingaftermath.client.mixin;

import io.github.safedecimal.decayingaftermath.client.MedicalClient;
import io.github.safedecimal.decayingaftermath.client.SurvivalVision;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GameRenderer.class)
public abstract class UnconsciousVisionMixin {
    @Shadow @Final private Minecraft minecraft;

    // Vanilla collects world post effects in update and applies them before any GUI is drawn.
    @Inject(method = "update(Lnet/minecraft/client/DeltaTracker;)V", at = @At("TAIL"))
    private void decayingAftermath$updateVision(DeltaTracker delta, CallbackInfo ci) {
        var effects = ((GameRenderer) (Object) this).getRequestedPostEffects();
        MedicalClient.requestConsciousnessVision(minecraft, effects);
        SurvivalVision.request(minecraft, effects, delta.getRealtimeDeltaTicks() / 20f);
    }
}
