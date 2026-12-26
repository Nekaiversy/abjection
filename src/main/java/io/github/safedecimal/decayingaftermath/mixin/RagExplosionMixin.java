package io.github.safedecimal.decayingaftermath.mixin;

import io.github.safedecimal.decayingaftermath.ragdola.RagWorld;
import net.minecraft.world.level.ServerExplosion;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ServerExplosion.class)
abstract class RagExplosionMixin {
    @Inject(method="explode()I",at=@At("HEAD"))
    private void abjection$blastBodies(CallbackInfoReturnable<Integer> info){
        RagWorld.explosion((ServerExplosion)(Object)this);
    }
}
