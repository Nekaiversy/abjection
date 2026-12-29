package io.github.safedecimal.decayingaftermath.client.mixin;

import io.github.safedecimal.decayingaftermath.client.AmputationRenderState;
import io.github.safedecimal.decayingaftermath.compat.ClientMedicalVisuals;
import io.github.safedecimal.decayingaftermath.compat.MedicalVisualPayload;
import io.github.safedecimal.decayingaftermath.medical.BodyPart;
import io.github.safedecimal.decayingaftermath.medical.LimbState;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.ArmedEntityRenderState;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.world.entity.Entity;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(PlayerModel.class)
public abstract class R15PlayerModelMixin {
    @Inject(method="setupAnim(Lnet/minecraft/client/renderer/entity/state/AvatarRenderState;)V",at=@At("HEAD"))
    private void abjection$restoreVanillaModel(AvatarRenderState state,CallbackInfo ci) {
        abjection$showBody((PlayerModel)(Object)this,state);
    }

    @Unique private static void abjection$showBody(PlayerModel model,AvatarRenderState state) {
        model.body.visible=true;
        model.leftArm.visible=true;model.rightArm.visible=true;
        model.leftLeg.visible=true;model.rightLeg.visible=true;
        model.leftSleeve.visible=state.showLeftSleeve;model.rightSleeve.visible=state.showRightSleeve;
        model.leftPants.visible=state.showLeftPants;model.rightPants.visible=state.showRightPants;
        model.jacket.visible=state.showJacket;
    }

    @Inject(method="setupAnim(Lnet/minecraft/client/renderer/entity/state/AvatarRenderState;)V",at=@At("TAIL"))
    private void abjection$hideLegacyAndPoseBones(AvatarRenderState state,CallbackInfo ci) {
        PlayerModel model=(PlayerModel)(Object)this;
        // Vanilla hides the spectator body during setupAnim. Invisible players
        // also skip the R15 layer, so keep the full translucent vanilla mesh.
        if(state.isSpectator || state.isInvisible) {
            abjection$showBody(model,state);
            return;
        }
        Entity entity=Minecraft.getInstance().level==null?null:Minecraft.getInstance().level.getEntity(state.id);
        if(!(entity instanceof LivingEntity living)) return;
        var visual=ClientMedicalVisuals.forLiving(living);
        if(visual==null) return;
        model.body.visible=false;
        model.leftArm.visible=false;model.rightArm.visible=false;
        model.leftLeg.visible=false;model.rightLeg.visible=false;
        model.leftSleeve.visible=false;model.rightSleeve.visible=false;
        model.leftPants.visible=false;model.rightPants.visible=false;
        model.jacket.visible=false;

        LimbState left=MedicalVisualPayload.limb(visual.flags(BodyPart.LEFT_ARM.ordinal()));
        LimbState right=MedicalVisualPayload.limb(visual.flags(BodyPart.RIGHT_ARM.ordinal()));
        if(!left.canGrip()) clearHand((ArmedEntityRenderState)state,net.minecraft.world.entity.HumanoidArm.LEFT);
        if(!right.canGrip()) clearHand((ArmedEntityRenderState)state,net.minecraft.world.entity.HumanoidArm.RIGHT);
    }

    @Unique private static void clearHand(ArmedEntityRenderState state,net.minecraft.world.entity.HumanoidArm arm) {
        if(arm==net.minecraft.world.entity.HumanoidArm.LEFT) {
            state.leftHandItemStack=net.minecraft.world.item.ItemStack.EMPTY;
            state.leftHandItemState.clear();state.leftArmPose=HumanoidModel.ArmPose.EMPTY;
        } else {
            state.rightHandItemStack=net.minecraft.world.item.ItemStack.EMPTY;
            state.rightHandItemState.clear();state.rightArmPose=HumanoidModel.ArmPose.EMPTY;
        }
    }


}
