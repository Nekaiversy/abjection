package io.github.safedecimal.decayingaftermath.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import io.github.safedecimal.decayingaftermath.anatomy.Anatomy;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(Projectile.class)
abstract class PartProjectileMixin {
    @WrapOperation(method="hitTargetOrDeflectSelf",at=@At(value="INVOKE",
            target="Lnet/minecraft/world/entity/projectile/Projectile;onHit(Lnet/minecraft/world/phys/HitResult;)V"))
    private void abjection$impact(Projectile projectile, HitResult result, Operation<Void> original) {
        if (result instanceof EntityHitResult hit && !projectile.level().isClientSide()) {
            try (var scope = Anatomy.contact(projectile,hit)) {
                original.call(projectile,result);
            }
        } else original.call(projectile,result);
    }
}
