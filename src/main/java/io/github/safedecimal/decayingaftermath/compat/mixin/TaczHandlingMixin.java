package io.github.safedecimal.decayingaftermath.compat.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import io.github.safedecimal.decayingaftermath.compat.GunHandling;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

/** Both operator cooldowns and the local ADS interpolator read this base, before attachment modifiers. */
@Pseudo
@Mixin(targets="com.tacz.guns.resource.pojo.data.gun.GunData", remap=false)
abstract class TaczHandlingMixin {
    @Shadow public abstract float getWeight();

    @ModifyReturnValue(method="getDrawTime()F", at=@At("RETURN"), require=0)
    private float abjection$drawTime(float original) { return GunHandling.draw(original, getWeight()); }

    @ModifyReturnValue(method="getAimTime()F", at=@At("RETURN"), require=0)
    private float abjection$aimTime(float original) { return GunHandling.aim(original, getWeight()); }
}
