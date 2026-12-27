package io.github.safedecimal.decayingaftermath.compat.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import io.github.safedecimal.decayingaftermath.anatomy.Anatomy;
import io.github.safedecimal.decayingaftermath.compat.TaczImpact;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;

/** The endpoints already include TaCZ block clipping, including for penetrating projectiles. */
@Pseudo
@Mixin(targets="com.tacz.guns.entity.EntityKineticBullet", remap=false)
abstract class TaczBulletMixin {
    @Shadow public abstract Identifier getGunId();
    @Shadow public abstract Identifier getAmmoId();

    @WrapOperation(method="onBulletTick", at=@At(value="INVOKE",
            target="Lcom/tacz/guns/entity/EntityKineticBullet;onHitEntity(Lcom/tacz/guns/util/TacHitResult;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/Vec3;)V"), require=0)
    private void abjection$contact(@Coerce Entity projectile, @Coerce EntityHitResult hit,
            Vec3 from, Vec3 to, Operation<Void> original) {
        if (projectile.level() instanceof ServerLevel && hit.getEntity() instanceof LivingEntity living
                && Anatomy.segmented(living)) {
            try (var shot=new TaczImpact(projectile,living,hit,from,to,getGunId(),getAmmoId())) {
                original.call(projectile,hit,from,to);
            }
        } else original.call(projectile,hit,from,to);
    }
}
