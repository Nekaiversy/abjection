package io.github.safedecimal.decayingaftermath.mixin;

import io.github.safedecimal.decayingaftermath.ragdola.RagWorld;
import io.github.safedecimal.decayingaftermath.anatomy.MobInjuries;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.Pose;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LivingEntity.class)
abstract class RagDamageMixin {
    @Inject(method="getDimensions",at=@At("RETURN"),cancellable=true)
    private void abjection$proneSize(Pose pose,CallbackInfoReturnable<EntityDimensions> ci) {
        if ((Object)this instanceof Mob mob && MobInjuries.injured(mob))
            ci.setReturnValue(MobInjuries.dimensions(mob,pose,ci.getReturnValue()));
    }

    // Apply before the victim's armor once, including mobs with custom attack overrides.
    @WrapMethod(method="hurtServer")
    private boolean abjection$armStrength(ServerLevel level,DamageSource source,float amount,Operation<Boolean> original) {
        if (source.getEntity() instanceof Mob attacker && MobInjuries.injured(attacker)
                && (source.getDirectEntity()==attacker || source.is(DamageTypeTags.IS_PROJECTILE))
                && !source.is(DamageTypeTags.IS_EXPLOSION)) {
            float strength=MobInjuries.attackStrength(attacker);
            if (strength<=0) return false;
            amount*=strength;
        }
        return original.call(level,source,amount);
    }

    // Vanilla advances this state only on the client. Reconstruct the gait on the server
    // from its own movement so a leg does not stay vertical during an authoritative ray cast.
    @Inject(method="aiStep",at=@At("TAIL"))
    private void abjection$serverStride(CallbackInfo ci) {
        LivingEntity entity=(LivingEntity)(Object)this;
        if(entity.level() instanceof ServerLevel && (entity instanceof Mob || entity instanceof net.minecraft.server.level.ServerPlayer))
            entity.calculateEntityAnimation(false);
    }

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
        if(living instanceof Mob&&living.getHealth()<before) {
            float applied=before-living.getHealth();
            if(!io.github.safedecimal.decayingaftermath.compat.TaczImpact.capture(living,source,applied))
                RagWorld.hurt(living,source,applied);
        }
    }
}
