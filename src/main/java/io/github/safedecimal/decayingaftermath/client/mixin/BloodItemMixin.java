package io.github.safedecimal.decayingaftermath.client.mixin;

import io.github.safedecimal.decayingaftermath.blooda.BladeFilm;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import io.github.safedecimal.decayingaftermath.blooda.BloodGear;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.ItemOwner;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

@Mixin(ItemModelResolver.class)
abstract class BloodItemMixin {
    @Inject(method="updateForTopItem",at=@At("RETURN"))
    private void abjection$blade(ItemStackRenderState state,ItemStack stack,ItemDisplayContext context,
            Level level,ItemOwner owner,int seed,CallbackInfo ci) {
        if(state.isEmpty() || context==ItemDisplayContext.GUI || !(stack.is(ItemTags.SWORDS)||stack.is(ItemTags.AXES)))return;
        int rgb=BloodGear.color(stack);
        if(rgb<0)return;
        var layer=((BloodItemAccessor)state).abjection$firstLayer();
        ((BladeFilm)(Object)layer).abjection$setPigment(rgb);
        state.appendModelIdentityElement(rgb);
    }
}
