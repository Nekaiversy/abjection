package io.github.safedecimal.decayingaftermath.client.mixin;

import io.github.safedecimal.decayingaftermath.blooda.BladeFilm;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.resources.model.geometry.ItemQuads;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;

@Mixin(ItemStackRenderState.LayerRenderState.class)
abstract class BloodLayerMixin implements BladeFilm {
    @Shadow private ItemQuads quads;
    @Unique private int abjection$rgb=-1;

    @Override public void abjection$setPigment(int rgb) { abjection$rgb=rgb; }
    @Inject(method="clear",at=@At("HEAD"))
    private void abjection$clear(CallbackInfo ci) { abjection$rgb=-1; }

    @Inject(method="submit",at=@At(value="INVOKE",target="Lcom/mojang/blaze3d/vertex/PoseStack;popPose()V"))
    private void abjection$film(PoseStack pose,SubmitNodeCollector out,int light,int overlay,int outline,CallbackInfo ci) {
        if(abjection$rgb>=0)BladeFilm.submit(quads,abjection$rgb,pose,out);
    }
}
