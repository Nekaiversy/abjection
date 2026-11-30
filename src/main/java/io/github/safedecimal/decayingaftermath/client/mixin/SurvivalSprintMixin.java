package io.github.safedecimal.decayingaftermath.client.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import io.github.safedecimal.decayingaftermath.client.ClientMedicalState;
import io.github.safedecimal.decayingaftermath.medical.SurvivalMovementPolicy;
import net.minecraft.client.player.LocalPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(LocalPlayer.class)
public abstract class SurvivalSprintMixin {
    @WrapOperation(method = "isSprintingPossible", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/player/LocalPlayer;hasEnoughFoodToDoExhaustiveManoeuvres()Z"))
    private boolean abjection$useMedicalSprintGate(LocalPlayer player, Operation<Boolean> original) {
        if (player.isCreative() || player.isSpectator() || !ClientMedicalState.received()) return original.call(player);
        return SurvivalMovementPolicy.canSprint(ClientMedicalState.snapshot());
    }
}
