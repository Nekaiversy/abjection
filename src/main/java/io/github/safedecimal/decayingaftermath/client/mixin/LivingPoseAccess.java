package io.github.safedecimal.decayingaftermath.client.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.renderer.entity.AgeableMobRenderer;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(LivingEntityRenderer.class)
public interface LivingPoseAccess {
    @Invoker("setupRotations") void abjection$rotate(LivingEntityRenderState state, PoseStack pose,
                                                     float yaw, float scale);
    @Invoker("scale") void abjection$scale(LivingEntityRenderState state, PoseStack pose);

    @Mixin(AgeableMobRenderer.class)
    interface Ageable {
        @Accessor("adultModel") EntityModel<?> abjection$adult();
        @Accessor("babyModel") EntityModel<?> abjection$baby();
    }
}
