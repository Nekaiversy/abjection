package io.github.safedecimal.decayingaftermath.client.mixin;

import io.github.safedecimal.decayingaftermath.client.CoopInteractionClient;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Cosmetic client outline only; no glowing flag or server entity state is changed. */
@Mixin(EntityRenderer.class)
public abstract class CoopHighlightMixin {
    @Inject(method = "extractRenderState(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/client/renderer/entity/state/EntityRenderState;F)V", at = @At("TAIL"))
    private void abjection$highlightPatient(Entity entity, EntityRenderState state, float partialTick, CallbackInfo ci) {
        if (state.outlineColor == EntityRenderState.NO_OUTLINE && CoopInteractionClient.highlight(entity))
            state.outlineColor = 0x9FFFFFFF;
    }
}
