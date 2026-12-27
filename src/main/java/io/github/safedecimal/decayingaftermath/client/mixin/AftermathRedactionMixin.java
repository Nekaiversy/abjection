package io.github.safedecimal.decayingaftermath.client.mixin;

import io.github.safedecimal.decayingaftermath.client.AftermathClient;
import io.github.safedecimal.decayingaftermath.client.AftermathCorpse;
import io.github.safedecimal.decayingaftermath.ragdola.RagClient;
import io.github.safedecimal.decayingaftermath.anatomy.Anatomy;
import io.github.safedecimal.decayingaftermath.anatomy.MobInjuries;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(EntityRenderer.class)
public abstract class AftermathRedactionMixin {
    @Inject(method="extractRenderState(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/client/renderer/entity/state/EntityRenderState;F)V",at=@At("TAIL"))
    private void decayingAftermath$hideIdentities(Entity entity,EntityRenderState state,float partial,CallbackInfo ci) {
        if (entity instanceof LivingEntity living) {
            state.setData(RagClient.IDENTITY, entity.getUUID());
            if (MobInjuries.injured(living)) state.setData(RagClient.INJURED,Anatomy.rest(living,partial));
        }
        if (entity instanceof AftermathCorpse || (entity instanceof Player && AftermathClient.depression())) {
            state.nameTag=null;state.scoreText=null;
        }
    }
}
