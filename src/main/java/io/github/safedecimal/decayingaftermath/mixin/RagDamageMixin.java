package io.github.safedecimal.decayingaftermath.mixin;

import io.github.safedecimal.decayingaftermath.ragdola.RagWorld;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.damagesource.DamageSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LivingEntity.class)
abstract class RagDamageMixin {
    // Capture armor before vanilla takes equipment out of its slots. AFTER_DEATH is a fallback
    // for mobs whose death path does not call dropAllDeathLoot.
    @Inject(method="die",at=@At(value="INVOKE",
            target="Lnet/minecraft/world/entity/LivingEntity;dropAllDeathLoot(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/damagesource/DamageSource;)V"))
    private void abjection$beforeLoot(DamageSource source,CallbackInfo ci){
        if((Object)this instanceof Mob mob)RagWorld.death(mob,source);
    }

    @WrapMethod(method="actuallyHurt")
    private void abjection$afterMobMitigation(ServerLevel level, DamageSource source,float amount,Operation<Void> original){
        LivingEntity living=(LivingEntity)(Object)this;
        float before=living.getHealth();
        original.call(level,source,amount);
        if(living instanceof Mob&&living.getHealth()<before)RagWorld.hurt(living,source,before-living.getHealth());
    }
}
