package io.github.safedecimal.decayingaftermath.compat.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import io.github.safedecimal.decayingaftermath.compat.MedicalVisualNetwork;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

/** Leave Jade's visibility, absorption, armor, status and formatting settings in control. */
@Pseudo
@Mixin(targets = "snownee.jade.addon.vanilla.EntityHealthAndArmorProvider$Client", remap = false)
abstract class JadeHealthMixin {
    @WrapOperation(method = "appendTooltip", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/LivingEntity;getHealth()F"), require = 0)
    private float abjection$condition(LivingEntity entity, Operation<Float> original) {
        return MedicalVisualNetwork.visibleHealth(entity, original.call(entity));
    }
}
