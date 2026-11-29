package io.github.safedecimal.decayingaftermath.client.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import io.github.safedecimal.decayingaftermath.client.InjuredAnimations;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.world.entity.HumanoidArm;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Directly enforces amputated limb hiding and injured poses on PlayerModel.setupAnim(AvatarRenderState). */
@Mixin(PlayerModel.class)
public abstract class PlayerModelMixin {
    @Inject(method = "setupAnim(Lnet/minecraft/client/renderer/entity/state/AvatarRenderState;)V", at = @At("TAIL"))
    private void abjection$applyPlayerModelAmputationAndPose(AvatarRenderState state, CallbackInfo ci) {
        InjuredAnimations.apply((PlayerModel) (Object) this, state);
    }

    @Inject(method = "translateToHand(Lnet/minecraft/client/renderer/entity/state/AvatarRenderState;Lnet/minecraft/world/entity/HumanoidArm;Lcom/mojang/blaze3d/vertex/PoseStack;)V",
            at = @At("HEAD"), cancellable = true)
    private void abjection$hideItemInAmputatedHand(AvatarRenderState state, HumanoidArm arm, PoseStack poseStack, CallbackInfo ci) {
        if (InjuredAnimations.isArmAmputated(state, arm)) {
            poseStack.scale(0f, 0f, 0f);
            ci.cancel();
        }
    }
}
