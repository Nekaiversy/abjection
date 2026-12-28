package io.github.safedecimal.decayingaftermath.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import io.github.safedecimal.decayingaftermath.anatomy.Anatomy;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.phys.HitResult;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySelector;
import net.minecraft.world.phys.EntityHitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** The attack packet supplies an entity id, never the trusted bone or damage. Re-pick on the server. */
@Mixin(ServerGamePacketListenerImpl.class)
abstract class PartAttackMixin {
    @WrapOperation(method="handleAttack", at=@At(value="INVOKE",
            target="Lnet/minecraft/server/level/ServerPlayer;attack(Lnet/minecraft/world/entity/Entity;)V"))
    private void abjection$attack(ServerPlayer actor, Entity target, Operation<Void> original) {
        if (!Anatomy.segmented(target)) {
            original.call(actor,target);
            return;
        }
        var range = actor.getMainHandItem().get(DataComponents.ATTACK_RANGE);
        HitResult result;
        if (range!=null) {
            result = range.getClosesetHit(actor,1,EntitySelector.CAN_BE_PICKED);
        } else {
            double reach = actor.entityInteractionRange();
            var eye = actor.getEyePosition();
            var block = actor.pick(reach,1,false);
            double limit = eye.distanceToSqr(block.getLocation());
            var delta = actor.getViewVector(1).scale(Math.sqrt(limit));
            result = ProjectileUtil.getEntityHitResult(actor,eye,eye.add(delta),
                    actor.getBoundingBox().expandTowards(delta).inflate(1),EntitySelector.CAN_BE_PICKED,limit);
        }
        if (!(result instanceof EntityHitResult hit) || hit.getEntity()!=target) return;
        try (var scope = Anatomy.contact(actor,hit)) {
            original.call(actor,target);
        }
    }
}
