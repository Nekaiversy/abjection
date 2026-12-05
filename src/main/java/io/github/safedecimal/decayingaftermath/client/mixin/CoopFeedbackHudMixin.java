package io.github.safedecimal.decayingaftermath.client.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import io.github.safedecimal.decayingaftermath.client.CoopInteractionClient;
import io.github.safedecimal.decayingaftermath.client.CoopActivityHud;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Gui.class)
public abstract class CoopFeedbackHudMixin {
    @Inject(method = "extractRenderState(Lnet/minecraft/client/DeltaTracker;ZZ)V", at = @At("TAIL"))
    private void abjection$cinematicInteractionFeedback(DeltaTracker delta, boolean renderHud, boolean renderToasts,
            CallbackInfo ci, @Local GuiGraphicsExtractor graphics) {
        CoopInteractionClient.extractFeedback(graphics);
        CoopInteractionClient.extractTargetHint(graphics);
        CoopActivityHud.extract(graphics);
    }
}
