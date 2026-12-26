package io.github.safedecimal.decayingaftermath.mixin;

import io.github.safedecimal.decayingaftermath.ragdola.RagWorld;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.damagesource.DamageSource;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(LivingEntity.class)
abstract class RagDamageMixin {
    @WrapMethod(method="actuallyHurt")
    private void abjection$afterMobMitigation(ServerLevel level, DamageSource source,float amount,Operation<Void> original){
        LivingEntity living=(LivingEntity)(Object)this;
        float before=living.getHealth();
        original.call(level,source,amount);
        if(living instanceof Mob&&living.getHealth()<before)RagWorld.hurt(living,source,before-living.getHealth());
    }
}
