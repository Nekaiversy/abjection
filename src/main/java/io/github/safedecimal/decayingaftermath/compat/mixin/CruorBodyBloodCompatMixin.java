package io.github.safedecimal.decayingaftermath.compat.mixin;

import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets = "com.raiiiden.cruor.client.body.BodyBlood", remap = false)
abstract class CruorBodyBloodCompatMixin {
    @Inject(method = "drip(Lnet/minecraft/world/entity/LivingEntity;Lcom/raiiiden/cruor/client/body/BodyBlood$Body;F)V",
            at = @At("HEAD"), cancellable = true, require = 0, remap = false)
    private void abjection$suppressDuplicateDrip(LivingEntity victim, @Coerce Object body, float size, CallbackInfo ci) {
        if(victim instanceof net.minecraft.world.entity.player.Player || victim instanceof net.minecraft.world.entity.Mob)ci.cancel();
    }
}
