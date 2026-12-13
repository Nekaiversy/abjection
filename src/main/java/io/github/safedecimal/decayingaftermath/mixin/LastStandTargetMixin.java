package io.github.safedecimal.decayingaftermath.mixin;

import io.github.safedecimal.decayingaftermath.server.ServerMedicalSystem;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.targeting.TargetingConditions;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Mob.getTarget and setTarget both validate the target here, including retaliation and cached targets. */
@Mixin(Mob.class)
public abstract class LastStandTargetMixin {
    @Inject(method = "asValidTarget", at = @At("HEAD"), cancellable = true)
    private void abjection$dropLastStandTarget(LivingEntity target, CallbackInfoReturnable<LivingEntity> cir) {
        if (target instanceof ServerPlayer player && ServerMedicalSystem.inLastStand(player)) cir.setReturnValue(null);
    }

    /** Non-combat AI sensors can look at or follow players without checking canBeSeenAsEnemy. */
    @Mixin(TargetingConditions.class)
    public abstract static class Perception {
        @Inject(method = "test", at = @At("HEAD"), cancellable = true)
        private void abjection$hideLastStand(ServerLevel level, LivingEntity observer, LivingEntity candidate,
                CallbackInfoReturnable<Boolean> cir) {
            if (observer instanceof Mob && candidate instanceof ServerPlayer player && ServerMedicalSystem.inLastStand(player))
                cir.setReturnValue(false);
        }
    }
}
