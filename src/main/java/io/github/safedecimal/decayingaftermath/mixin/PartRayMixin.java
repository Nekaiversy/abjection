package io.github.safedecimal.decayingaftermath.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import io.github.safedecimal.decayingaftermath.anatomy.PartRay;
import java.util.Collection;
import java.util.function.Predicate;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(ProjectileUtil.class)
public abstract class PartRayMixin {
    @WrapMethod(method="getEntityHitResult(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/AABB;Ljava/util/function/Predicate;D)Lnet/minecraft/world/phys/EntityHitResult;")
    private static EntityHitResult abjection$pick(Entity source, Vec3 from, Vec3 to, AABB box,
            Predicate<Entity> filter, double maxDistanceSqr, Operation<EntityHitResult> original) {
        var ray = new PartRay(source,from,to,box,filter,true,true,.14f,ClipContext.Block.OUTLINE);
        var hit = original.call(source,from,to,ray.search(),ray,maxDistanceSqr);
        return ray.nearest(source.level(),hit,maxDistanceSqr);
    }

    @WrapMethod(method="getEntityHitResult(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/AABB;Ljava/util/function/Predicate;F)Lnet/minecraft/world/phys/EntityHitResult;")
    private static EntityHitResult abjection$projectile(Level level, Entity source, Vec3 from, Vec3 to, AABB box,
            Predicate<Entity> filter, float margin, Operation<EntityHitResult> original) {
        var ray = new PartRay(source,from,to,box,filter,false,true,margin,ClipContext.Block.COLLIDER);
        var hit = original.call(level,source,from,to,ray.search(),ray,margin);
        return ray.nearest(level,hit,Double.POSITIVE_INFINITY);
    }

    @WrapMethod(method="getManyEntityHitResult(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/AABB;Ljava/util/function/Predicate;FLnet/minecraft/world/level/ClipContext$Block;ZZ)Ljava/util/Collection;")
    private static Collection<EntityHitResult> abjection$along(Level level, Entity source, Vec3 from, Vec3 to, AABB box,
            Predicate<Entity> filter, float margin, ClipContext.Block block, boolean includeInside, boolean adjust,
            Operation<Collection<EntityHitResult>> original) {
        var ray = new PartRay(source,from,to,box,filter,false,includeInside,margin,block);
        var others = original.call(level,source,from,to,ray.search(),ray,margin,block,includeInside,adjust);
        var contacts = ray.hits(level);
        if (contacts.isEmpty()) return others;
        contacts.addAll(others);
        return contacts;
    }
}
