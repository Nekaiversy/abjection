package io.github.safedecimal.decayingaftermath.client.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import io.github.safedecimal.decayingaftermath.client.AmputationRenderState;
import io.github.safedecimal.decayingaftermath.client.ClientMedicalState;
import io.github.safedecimal.decayingaftermath.client.MedicalBodyVoxelLayer;
import io.github.safedecimal.decayingaftermath.compat.ClientMedicalVisuals;
import io.github.safedecimal.decayingaftermath.compat.MedicalVisualPayload;
import io.github.safedecimal.decayingaftermath.medical.BodyPart;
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
        this.addLayer(new MedicalBodyVoxelLayer(this, slim));
    }

    @Inject(method = "extractRenderState(Lnet/minecraft/world/entity/Avatar;Lnet/minecraft/client/renderer/entity/state/AvatarRenderState;F)V",
            at = @At("TAIL"))
    private void abjection$extractAmputation(AvatarlikeEntity entity, AvatarRenderState state, float partialTick, CallbackInfo ci) {
        var visual = ClientMedicalVisuals.forLiving(entity);
        int mask = 0;
        if (visual != null) {
            for (BodyPart part : BodyPart.values()) {
                if (part.isLimb() && (visual.flags(part.ordinal()) & MedicalVisualPayload.FLAG_AMPUTATED) != 0) {
                    mask |= AmputationRenderState.bit(part);
                }
            }
        }
        state.setData(AmputationRenderState.MISSING_LIMBS, mask);
        if ((mask & AmputationRenderState.bit(BodyPart.RIGHT_ARM)) != 0) {
            state.showRightSleeve = false;
            state.rightHandItemState.clear();
        }
        if ((mask & AmputationRenderState.bit(BodyPart.LEFT_ARM)) != 0) {
            state.showLeftSleeve = false;
            state.leftHandItemState.clear();
        }
        if ((mask & AmputationRenderState.bit(BodyPart.RIGHT_LEG)) != 0) state.showRightPants = false;
        if ((mask & AmputationRenderState.bit(BodyPart.LEFT_LEG)) != 0) state.showLeftPants = false;
    }

    @Inject(method = "renderRightHand", at = @At("HEAD"), cancellable = true)
    private void abjection$hideAmputatedRightHand(PoseStack poseStack, SubmitNodeCollector collector,
            int light, Identifier skinTexture, boolean isRightArm, CallbackInfo ci) {
        if (ClientMedicalState.received() && Minecraft.getInstance().player != null
                && ClientMedicalState.snapshot().part(BodyPart.RIGHT_ARM).amputated()) {
            ci.cancel();
        }
    }

    @Inject(method = "renderLeftHand", at = @At("HEAD"), cancellable = true)
    private void abjection$hideAmputatedLeftHand(PoseStack poseStack, SubmitNodeCollector collector,
            int light, Identifier skinTexture, boolean isRightArm, CallbackInfo ci) {
        if (ClientMedicalState.received() && Minecraft.getInstance().player != null
                && ClientMedicalState.snapshot().part(BodyPart.LEFT_ARM).amputated()) {
            ci.cancel();
        }
    }
}
