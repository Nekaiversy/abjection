package io.github.safedecimal.decayingaftermath.compat.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import io.github.safedecimal.decayingaftermath.anatomy.Anatomy;
import io.github.safedecimal.decayingaftermath.anatomy.MobInjuries;
import java.util.Optional;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

/** Allow exposed arms outside vanilla's narrow box. Preserve TaCZ's team and latency checks. */
@Pseudo
@Mixin(targets="com.tacz.guns.util.EntityUtil", remap=false)
abstract class TaczRayMixin {
    @WrapOperation(method="getHitResult", at=@At(value="INVOKE",
            target="Lnet/minecraft/world/phys/AABB;clip(Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/Vec3;)Ljava/util/Optional;"), require=0)
    private static Optional<Vec3> abjection$limbs(AABB box, Vec3 from, Vec3 to, Operation<Optional<Vec3>> original,
                                                  Projectile projectile, Entity entity) {
        if (projectile.level() instanceof ServerLevel && entity instanceof LivingEntity living && Anatomy.segmented(entity)) {
            var pose=Anatomy.pose(living);
            var contact=Anatomy.clip(pose,from,to);
            if (contact!=null) return Optional.of(contact.point());
            // An old, rectangular target still surrounds missing limbs. For an
            // injured target, only accept a compensated hit if the same ray
            // also crosses surviving geometry at TaCZ's displaced position.
            if (MobInjuries.injured(living) || living instanceof Player && pose.size()<15) {
                var current=living.getBoundingBox();
                var offset=box.getCenter().subtract(current.getCenter());
                offset=new Vec3(offset.x,box.minY-current.minY,offset.z);
                if (offset.lengthSqr()<1e-10 || Anatomy.clip(pose,from.subtract(offset),to.subtract(offset))==null)
                    return Optional.empty();
            }
        }
        return original.call(box,from,to);
    }
}
