package io.github.safedecimal.decayingaftermath.client.mixin;

import io.github.safedecimal.decayingaftermath.blooda.BladeFilm;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(ItemStackRenderState.class)
public interface BloodItemAccessor {
    @Invoker("firstLayer") ItemStackRenderState.LayerRenderState abjection$firstLayer();
}
