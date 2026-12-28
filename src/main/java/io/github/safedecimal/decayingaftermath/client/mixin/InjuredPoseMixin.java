package io.github.safedecimal.decayingaftermath.client.mixin;

import io.github.safedecimal.decayingaftermath.client.AmputationRenderState;
import io.github.safedecimal.decayingaftermath.medical.LimbState;
import io.github.safedecimal.decayingaftermath.client.InjuredAnimations;
import io.github.safedecimal.decayingaftermath.medical.BodyPart;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Applies injured.json animations when badly hurt and collapsed ragdoll pose when unable to walk. */
@Mixin(HumanoidModel.class)
public abstract class InjuredPoseMixin<T extends HumanoidRenderState> {
    @Unique private int abjection$hiddenByAmputation;

    @Inject(method = "setupAnim(Lnet/minecraft/client/renderer/entity/state/HumanoidRenderState;)V", at = @At("HEAD"))
    private void abjection$restoreVisibility(T state, CallbackInfo ci) {
        int hidden = abjection$hiddenByAmputation;
        abjection$hiddenByAmputation = 0;
        HumanoidModel<?> model = (HumanoidModel<?>) (Object) this;
        if (hidden == 0 || model instanceof PlayerModel) return;
        if ((hidden & AmputationRenderState.bit(BodyPart.RIGHT_ARM)) != 0) model.rightArm.visible = true;
        if ((hidden & AmputationRenderState.bit(BodyPart.LEFT_ARM)) != 0) model.leftArm.visible = true;
        if ((hidden & AmputationRenderState.bit(BodyPart.RIGHT_LEG)) != 0) model.rightLeg.visible = true;
        if ((hidden & AmputationRenderState.bit(BodyPart.LEFT_LEG)) != 0) model.leftLeg.visible = true;
    }

    @Inject(method = "setupAnim(Lnet/minecraft/client/renderer/entity/state/HumanoidRenderState;)V", at = @At("TAIL"))
    private void abjection$applyInjuredOrCollapsedPose(T state, CallbackInfo ci) {
        if (state instanceof AvatarRenderState avatar) {
            HumanoidModel<?> model = (HumanoidModel<?>) (Object) this;
            InjuredAnimations.apply(model, avatar);
            Integer mask = avatar.getData(AmputationRenderState.MISSING_LIMBS);
            if (mask == null || mask < 0) return;
            Integer rightBits = avatar.getData(AmputationRenderState.RIGHT_ARM_SEGMENTS);
            Integer leftBits = avatar.getData(AmputationRenderState.LEFT_ARM_SEGMENTS);
            if (rightBits != null && rightBits >= 0) {
                var limb=LimbState.unpack(rightBits);
                if((limb.fractures()&LimbState.JOINT)!=0) model.rightArm.zRot=-.35f;
            }
            if(leftBits != null && leftBits >= 0) {
                var limb=LimbState.unpack(leftBits);
                if((limb.fractures()&LimbState.JOINT)!=0) model.leftArm.zRot=.35f;
            }
            if (mask == 0) {
                abjection$hide(model.rightArm,BodyPart.RIGHT_ARM,-1);
                abjection$hide(model.leftArm,BodyPart.LEFT_ARM,-1);
                abjection$hide(model.rightLeg,BodyPart.RIGHT_LEG,-1);
                abjection$hide(model.leftLeg,BodyPart.LEFT_LEG,-1);
                return;
            }
            abjection$hide(model.rightArm, BodyPart.RIGHT_ARM, mask);
            abjection$hide(model.leftArm, BodyPart.LEFT_ARM, mask);
            abjection$hide(model.rightLeg, BodyPart.RIGHT_LEG, mask);
            abjection$hide(model.leftLeg, BodyPart.LEFT_LEG, mask);
        }
    }

    @Unique
    private void abjection$hide(ModelPart modelPart, BodyPart part, int mask) {
        int bit = AmputationRenderState.bit(part);
        if ((mask & bit) != 0 && modelPart.visible) {
            modelPart.visible = false;
            abjection$hiddenByAmputation |= bit;
        }
    }
}
