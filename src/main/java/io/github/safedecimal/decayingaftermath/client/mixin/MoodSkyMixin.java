package io.github.safedecimal.decayingaftermath.client.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.renderpearl.api.commands.RenderPass;
import org.joml.Vector4f;
import io.github.safedecimal.decayingaftermath.client.SurvivalPerception;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SkyRenderer;
import net.minecraft.client.renderer.fog.FogRenderer;
import net.minecraft.client.renderer.state.level.SkyRenderState;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(SkyRenderer.class)
public abstract class MoodSkyMixin {
    @WrapMethod(method = "render")
    private void abjection$unfogBrightSky(SkyRenderState state, RenderPass pass, Vector4f color, Operation<Void> original) {
        boolean bright = Boolean.TRUE.equals(state.getData(SurvivalPerception.BRIGHT_SKY));
        var renderer = (GameRendererAccessor) Minecraft.getInstance().gameRenderer;
        if (bright) pass.setUniform("Fog", renderer.abjection$fogRenderer().getBuffer(FogRenderer.FogMode.NONE));
        try { original.call(state, pass, color); }
        finally { if (bright) pass.setUniform("Fog", renderer.abjection$fogRenderer().getBuffer(FogRenderer.FogMode.WORLD)); }
    }
}
