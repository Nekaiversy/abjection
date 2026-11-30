package io.github.safedecimal.decayingaftermath.mixin;

import io.github.safedecimal.decayingaftermath.server.ServerMedicalSystem;
import io.github.safedecimal.decayingaftermath.medical.SurvivalMovementPolicy;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.food.FoodData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(FoodData.class)
public abstract class PotionRegenerationMixin {
    @Shadow private float exhaustionLevel;
    @Shadow private int tickTimer;

    @Inject(method = "tick", at = @At("HEAD"), cancellable = true)
    private void abjection$mirrorNutrition(ServerPlayer player, CallbackInfo ci) {
        if (!ServerMedicalSystem.isReady(player) || player.isCreative() || player.isSpectator()) return;
        FoodData food = (FoodData) (Object) this;
        int level = SurvivalMovementPolicy.vanillaFoodLevel(ServerMedicalSystem.get(player).survival().nutrition());
        food.setFoodLevel(level);
        food.setSaturation(Math.min(food.getSaturationLevel(), level));
        exhaustionLevel = 0;
        tickTimer = 0;
        ci.cancel();
    }

    @Mixin(ServerPlayer.class)
    public abstract static class Peaceful {
        @Redirect(method = "tickRegeneration", at = @At(value = "INVOKE",
                target = "Lnet/minecraft/server/level/ServerPlayer;heal(F)V"))
        private void decayingAftermath$noPeacefulHp(ServerPlayer player, float amount) {
            if (!ServerMedicalSystem.isReady(player)) player.heal(amount);
        }
    }
}
