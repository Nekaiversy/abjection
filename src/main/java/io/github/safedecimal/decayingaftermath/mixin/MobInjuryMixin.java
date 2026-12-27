package io.github.safedecimal.decayingaftermath.mixin;

import io.github.safedecimal.decayingaftermath.anatomy.MobInjuries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Mob.class)
abstract class MobInjuryMixin {
    @Unique private boolean abjection$wasProne;

    @Inject(method="tick",at=@At("TAIL"))
    private void abjection$limbSupport(CallbackInfo ci) {
        Mob mob=(Mob)(Object)this;
        if (!MobInjuries.injured(mob) && !abjection$wasProne) return;
        MobInjuries.tick(mob);
        boolean prone=MobInjuries.prone(mob);
        if (prone!=abjection$wasProne) {
            abjection$wasProne=prone;
            mob.refreshDimensions();
        }
    }
    @Inject(method="canAttack",at=@At("HEAD"),cancellable=true)
    private void abjection$noTarget(LivingEntity target,CallbackInfoReturnable<Boolean> ci) {
        if (MobInjuries.armless((Mob)(Object)this)) ci.setReturnValue(false);
    }
    @Inject(method="doHurtTarget",at=@At("HEAD"),cancellable=true)
    private void abjection$noMelee(ServerLevel level,Entity target,CallbackInfoReturnable<Boolean> ci) {
        if (MobInjuries.armless((Mob)(Object)this)) ci.setReturnValue(false);
    }
}
