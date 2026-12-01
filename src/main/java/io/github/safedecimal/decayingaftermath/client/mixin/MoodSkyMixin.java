package io.github.safedecimal.decayingaftermath.client.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import io.github.safedecimal.decayingaftermath.client.SurvivalPerception;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SkyRenderer;
import net.minecraft.client.renderer.fog.FogRenderer;
import net.minecraft.client.renderer.state.level.SkyRenderState;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(SkyRenderer.class)
public abstract class MoodSkyMixin {
    @WrapMethod(method = "render")
    private void abjection$unfogBrightSky(GpuBufferSlice fog, SkyRenderState state, Operation<Void> original) {
        if (Boolean.TRUE.equals(state.getData(SurvivalPerception.BRIGHT_SKY))) {
            var renderer = (GameRendererAccessor) Minecraft.getInstance().gameRenderer;
            fog = renderer.abjection$fogRenderer().getBuffer(FogRenderer.FogMode.NONE);
        }
        original.call(fog, state);
    }
}
