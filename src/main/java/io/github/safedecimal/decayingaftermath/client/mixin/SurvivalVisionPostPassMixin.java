package io.github.safedecimal.decayingaftermath.client.mixin;

import com.mojang.blaze3d.buffers.Std140Builder;
import com.mojang.blaze3d.buffers.Std140SizeCalculator;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.commands.CommandEncoder;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import io.github.safedecimal.decayingaftermath.client.SurvivalVision;
import io.github.safedecimal.decayingaftermath.client.SurvivalVisionPostPassAccess;
import java.nio.ByteBuffer;
import java.util.List;
import java.util.Map;
import net.minecraft.client.renderer.PostPass;
import net.minecraft.client.renderer.UniformValue;
import net.minecraft.resources.Identifier;
import org.lwjgl.system.MemoryStack;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(PostPass.class)
public abstract class SurvivalVisionPostPassMixin implements SurvivalVisionPostPassAccess {
    @Unique private static final int ABJECTION_UNIFORM_USAGE = GpuBuffer.USAGE_UNIFORM | GpuBuffer.USAGE_COPY_DST;

    @Shadow @Final private RenderPipeline pipeline;
    @Shadow @Final private Map<String, GpuBuffer> customUniforms;

    @Inject(method = "<init>", at = @At("TAIL"))
    private void abjection$makeVisionUniformWritable(RenderPipeline pipeline, Identifier outputTargetId,
            Map<String, List<UniformValue>> uniforms, List<PostPass.Input> inputs, CallbackInfo ci) {
        if (!isDynamicVisionPass()) return;
        GpuBuffer original = customUniforms.get("VisionConfig");
        if (original == null || original.isClosed()) return;
        try (MemoryStack stack = MemoryStack.stackPush()) {
            ByteBuffer neutral = Std140Builder.onStack(stack, new Std140SizeCalculator().putVec4().putVec4().get())
                    .putVec4(2f, 0f, 0f, -1f).putVec4(0f, 0f, 0f, 0f).get();
            GpuBuffer writable = RenderSystem.getDevice().createBuffer(
                    () -> "abjection survival vision config", ABJECTION_UNIFORM_USAGE, neutral);
            customUniforms.put("VisionConfig", writable);
            original.close();
        }
    }

    @Inject(method = "addToFrame", at = @At("HEAD"))
    private void abjection$updateVisionUniform(CallbackInfo ci) {
        if (isDynamicVisionPass()) SurvivalVision.updateDynamicUniform((SurvivalVisionPostPassAccess) this);
    }

    @Unique
    private boolean isDynamicVisionPass() {
        return pipeline.getLocation().getNamespace().equals("abjection")
                && pipeline.getLocation().getPath().startsWith("survival_dynamic/");
    }

    @Override
    public void abjection$updateVisionUniform(float pixelSize, float pixelAmount, float blurRadius, float breathPhase,
            float vignette) {
        RenderSystem.assertOnRenderThread();
        GpuBuffer buffer = customUniforms.get("VisionConfig");
        if (buffer == null || buffer.isClosed()) return;
        try (MemoryStack stack = MemoryStack.stackPush()) {
            ByteBuffer data = Std140Builder.onStack(stack, new Std140SizeCalculator().putVec4().putVec4().get())
                    .putVec4(pixelSize, pixelAmount, blurRadius, breathPhase >= 0f ? -1f - breathPhase : -1f)
                    .putVec4(vignette, 0f, 0f, 0f).get();
            CommandEncoder encoder = RenderSystem.getDevice().createCommandEncoder();
            encoder.writeToBuffer(buffer.slice(), data);
            encoder.submit();
        }
    }
}
