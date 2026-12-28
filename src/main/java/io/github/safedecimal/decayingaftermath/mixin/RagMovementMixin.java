package io.github.safedecimal.decayingaftermath.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import io.github.safedecimal.decayingaftermath.ragdola.RagSpace;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import io.github.safedecimal.decayingaftermath.ragdola.RagWorld;
import net.minecraft.world.entity.player.Player;

/** Add the actual pieces to the same obstacle list vanilla uses for sliding and step-up. */
@Mixin(Entity.class)
public abstract class RagMovementMixin {
    // Suffocation and sight checks must originate at the physical head under a low ceiling.
    @Inject(method="getEyePosition()Lnet/minecraft/world/phys/Vec3;",at=@At("HEAD"),cancellable=true)
    private void abjection$proneEyes(CallbackInfoReturnable<Vec3> ci) {
        if (!((Object)this instanceof Player player)) return;
        var body=RagWorld.live(player);
        if(body==null)return;
        for (var part:body.segments()) if (part.name().equals("head")) {
            ci.setReturnValue(part.center().add(0,part.half().y*.22,0));
            return;
        }
    }

    @WrapOperation(method = "collide(Lnet/minecraft/world/phys/Vec3;)Lnet/minecraft/world/phys/Vec3;",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/Level;getEntityCollisions(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/phys/AABB;)Ljava/util/List;"))
    private List<VoxelShape> abjection$ragObstacles(Level level, Entity mover, AABB query,
            Operation<List<VoxelShape>> original, Vec3 movement) {
        var vanilla = original.call(level, mover, query);
        if (!(mover instanceof LivingEntity) || !mover.isAlive() || mover.noPhysics || mover.isSpectator())
            return vanilla;
        List<VoxelShape> result = null;
        for (var body : RagSpace.near(level, query)) {
            if (!body.dead() && mover.getUUID().equals(body.owner())) continue;
            boolean pushed = false;
            for (var part : body.segments()) {
                AABB box = part.bounds();
                if (!box.intersects(query)) continue;
                if (result == null) result = new ArrayList<>(vanilla);
                result.add(Shapes.create(box));
                if (pushed || level.isClientSide() || body.physics() == null) continue;
                var start = mover.getBoundingBox();
                if (movement.horizontalDistanceSqr() < .0009 || box.maxY <= start.minY + .035
                        || !start.expandTowards(movement).intersects(box)) continue;
                var approach = part.center().subtract(start.getCenter()).multiply(1, 0, 1).normalize();
                double speed = approach.dot(movement);
                if (speed > .025) {
                    body.physics().impulse(part.center(), approach.scale(Math.min(.18, speed * .32)));
                    pushed = true;
                }
            }
        }
        return result == null ? vanilla : result;
    }
}
