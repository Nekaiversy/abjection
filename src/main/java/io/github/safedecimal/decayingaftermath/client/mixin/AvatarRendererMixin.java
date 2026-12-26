package io.github.safedecimal.decayingaftermath.client.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import io.github.safedecimal.decayingaftermath.client.AmputationRenderState;
import io.github.safedecimal.decayingaftermath.client.ClientMedicalState;
import io.github.safedecimal.decayingaftermath.client.MedicalBodyVoxelLayer;
import io.github.safedecimal.decayingaftermath.client.R15BodyLayer;
import io.github.safedecimal.decayingaftermath.client.Backpack3dRenderer;
import io.github.safedecimal.decayingaftermath.client.BriefcaseRenderer;
import io.github.safedecimal.decayingaftermath.medical.SurvivalItems;
import io.github.safedecimal.decayingaftermath.server.ServerBriefcases;
import io.github.safedecimal.decayingaftermath.server.ServerBackpackSystem;
import io.github.safedecimal.decayingaftermath.compat.ClientMedicalVisuals;
import io.github.safedecimal.decayingaftermath.compat.MedicalVisualPayload;
import io.github.safedecimal.decayingaftermath.medical.BodyPart;
import io.github.safedecimal.decayingaftermath.medical.LimbState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Avatar;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Attaches 3D voxel wound/bandage/splint/tourniquet/stump layers and hides amputated first-person & sleeve limbs. */
@Mixin(AvatarRenderer.class)
public abstract class AvatarRendererMixin<AvatarlikeEntity extends Avatar & net.minecraft.client.entity.ClientAvatarEntity>
        extends LivingEntityRenderer<AvatarlikeEntity, AvatarRenderState, PlayerModel> {

    private AvatarRendererMixin(EntityRendererProvider.Context ctx, PlayerModel model, float shadow) {
        super(ctx, model, shadow);
    }

    @Inject(method = "<init>", at = @At("TAIL"))
    private void abjection$addVoxelMedicalLayer(EntityRendererProvider.Context context, boolean slim, CallbackInfo ci) {
        io.github.safedecimal.decayingaftermath.client.RagPlayerMesh.equipment(context.getEquipmentAssets());
        this.addLayer(new MedicalBodyVoxelLayer(this, slim));
        this.addLayer(new R15BodyLayer(this, slim));
        this.addLayer(new Backpack3dRenderer(this));
        this.addLayer(new BriefcaseRenderer(this));
    }

    @Inject(method = "extractRenderState(Lnet/minecraft/world/entity/Avatar;Lnet/minecraft/client/renderer/entity/state/AvatarRenderState;F)V",
            at = @At("TAIL"))
    private void abjection$extractAmputation(AvatarlikeEntity entity, AvatarRenderState state, float partialTick, CallbackInfo ci) {
        io.github.safedecimal.decayingaftermath.blooda.BloodaClient.extractSkin(entity,state);
        state.setData(Backpack3dRenderer.WORN, entity instanceof net.minecraft.world.entity.player.Player player
                && ServerBackpackSystem.hasBackpack(player));
        BriefcaseRenderer.extract(state, entity instanceof net.minecraft.world.entity.player.Player owner
                ? ServerBriefcases.worn(owner) : 0, SurvivalItems.GMAN_BRIEFCASE);
        var visual = ClientMedicalVisuals.forLiving(entity);
        if (visual == null) {
            state.setData(AmputationRenderState.MISSING_LIMBS, -1);
            state.setData(AmputationRenderState.LEFT_ARM_SEGMENTS, -1);
            state.setData(AmputationRenderState.RIGHT_ARM_SEGMENTS, -1);
            return;
        }
        int mask = 0;
        for (BodyPart part : BodyPart.values()) {
            if (part.isLimb() && MedicalVisualPayload.limb(visual.flags(part.ordinal())).retained()==0) {
                mask |= AmputationRenderState.bit(part);
            }
        }
        int rightLimb=MedicalVisualPayload.limb(visual.flags(BodyPart.RIGHT_ARM.ordinal())).packed();
        int leftLimb=MedicalVisualPayload.limb(visual.flags(BodyPart.LEFT_ARM.ordinal())).packed();
        state.setData(AmputationRenderState.MISSING_LIMBS, mask);
        state.setData(AmputationRenderState.LEFT_ARM_SEGMENTS,leftLimb);
        state.setData(AmputationRenderState.RIGHT_ARM_SEGMENTS,rightLimb);
        if ((mask & AmputationRenderState.bit(BodyPart.RIGHT_ARM)) != 0) state.showRightSleeve = false;
        if (!LimbState.unpack(rightLimb).canGrip()) {
            state.rightHandItemState.clear();state.rightHandItemStack=net.minecraft.world.item.ItemStack.EMPTY;
            state.rightArmPose=net.minecraft.client.model.HumanoidModel.ArmPose.EMPTY;
        }
        if ((mask & AmputationRenderState.bit(BodyPart.LEFT_ARM)) != 0) state.showLeftSleeve = false;
        if (!LimbState.unpack(leftLimb).canGrip()) {
            state.leftHandItemState.clear();state.leftHandItemStack=net.minecraft.world.item.ItemStack.EMPTY;
            state.leftArmPose=net.minecraft.client.model.HumanoidModel.ArmPose.EMPTY;
        }

        if ((mask & AmputationRenderState.bit(BodyPart.RIGHT_LEG)) != 0) state.showRightPants = false;
        if ((mask & AmputationRenderState.bit(BodyPart.LEFT_LEG)) != 0) state.showLeftPants = false;
    }

    @Inject(method = "submitRightHand", at = @At("HEAD"), cancellable = true)
    private void abjection$hideAmputatedRightHand(PoseStack poseStack, SubmitNodeCollector collector,
            int light, Identifier skinTexture, boolean isRightArm, CallbackInfo ci) {
        if (ClientMedicalState.received() && Minecraft.getInstance().player != null
                && !ClientMedicalState.snapshot().part(BodyPart.RIGHT_ARM).limb().canGrip()) {
            ci.cancel();
        }
    }

    @Inject(method = "submitLeftHand", at = @At("HEAD"), cancellable = true)
    private void abjection$hideAmputatedLeftHand(PoseStack poseStack, SubmitNodeCollector collector,
            int light, Identifier skinTexture, boolean isRightArm, CallbackInfo ci) {
        if (ClientMedicalState.received() && Minecraft.getInstance().player != null
                && !ClientMedicalState.snapshot().part(BodyPart.LEFT_ARM).limb().canGrip()) {
            ci.cancel();
        }
    }
}
