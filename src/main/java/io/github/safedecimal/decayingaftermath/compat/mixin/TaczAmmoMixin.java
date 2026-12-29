package io.github.safedecimal.decayingaftermath.compat.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import io.github.safedecimal.decayingaftermath.compat.TaczAmmo;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

/** Let TaCZ and other ammo providers take their rounds first. Only fill the shortfall. */
@Pseudo
@Mixin(targets="com.tacz.guns.api.item.ammo.AmmoSourceRegistry", remap=false)
abstract class TaczAmmoMixin {
    @ModifyReturnValue(method="hasAmmo(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/item/ItemStack;)Z",
            at=@At("RETURN"), require=0)
    private static boolean abjection$hasAmmo(boolean found, LivingEntity shooter, ItemStack gun) {
        return found || TaczAmmo.has(shooter,gun);
    }

    @ModifyReturnValue(method="consumeAmmo(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/item/ItemStack;I)I",
            at=@At("RETURN"), require=0)
    private static int abjection$reload(int taken, LivingEntity shooter, ItemStack gun, int requested) {
        return requested<=taken ? taken : taken+TaczAmmo.take(shooter,gun,requested-taken);
    }
}
