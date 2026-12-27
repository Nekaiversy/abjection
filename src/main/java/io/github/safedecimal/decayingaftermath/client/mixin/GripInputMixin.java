package io.github.safedecimal.decayingaftermath.client.mixin;

import io.github.safedecimal.decayingaftermath.client.ClientMedicalState;
import io.github.safedecimal.decayingaftermath.medical.LimbState;
import net.minecraft.client.Minecraft;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;

@Mixin(Minecraft.class)
public abstract class GripInputMixin {
    @Unique private boolean abjection$usable(InteractionHand hand) {
        var player=Minecraft.getInstance().player;
        if (player==null || player.isCreative() || player.isSpectator() || !ClientMedicalState.received()) return true;
        var arm=LimbState.arm(player.getMainArm()==HumanoidArm.LEFT,hand==InteractionHand.OFF_HAND);
        return ClientMedicalState.snapshot().part(arm).limb().canGrip();
    }

    @Inject(method="startUseItem",at=@At("HEAD"),cancellable=true)
    private void abjection$grabRagdoll(CallbackInfo ci) {
        if (abjection$usable(InteractionHand.MAIN_HAND)
                && io.github.safedecimal.decayingaftermath.ragdola.RagClient.startDrag(Minecraft.getInstance())) ci.cancel();
    }

    @Redirect(method="startUseItem",at=@At(value="INVOKE",
            target="Lnet/minecraft/world/InteractionHand;values()[Lnet/minecraft/world/InteractionHand;"))
    private InteractionHand[] abjection$usableHands() {
        return java.util.Arrays.stream(InteractionHand.values()).filter(this::abjection$usable).toArray(InteractionHand[]::new);
    }

    @Inject(method="startAttack",at=@At("HEAD"),cancellable=true)
    private void abjection$checkGrip(CallbackInfoReturnable<Boolean> ci) {
        if (!abjection$usable(InteractionHand.MAIN_HAND)) ci.setReturnValue(false);
    }

    @ModifyVariable(method="continueAttack",at=@At("HEAD"),argsOnly=true,ordinal=0)
    private boolean abjection$stopMining(boolean pressed) {
        return pressed && abjection$usable(InteractionHand.MAIN_HAND);
    }
}
