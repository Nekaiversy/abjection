package io.github.safedecimal.decayingaftermath.client.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import io.github.safedecimal.decayingaftermath.client.ClientMedicalState;
import io.github.safedecimal.decayingaftermath.medical.BodyPart;
import io.github.safedecimal.decayingaftermath.medical.LimbState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.FirstPersonHandsAndItemsRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.state.level.FirstPersonHandsAndItemsRenderState;
import net.minecraft.client.renderer.state.level.PlayerRenderState;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(FirstPersonHandsAndItemsRenderer.class)
public abstract class R15FirstPersonHandsMixin {
    @Inject(method="submitPlayerArm",at=@At("HEAD"),cancellable=true)
    private void abjection$hideDamagedHand(PoseStack pose,SubmitNodeCollector collector,int light,
            float equip,float swing,InteractionHand hand,HumanoidArm arm,PlayerRenderState state,CallbackInfo ci) {
        if(io.github.safedecimal.decayingaftermath.ragdola.RagWorld.live(Minecraft.getInstance().player)!=null ||
                Minecraft.getInstance().gui.screen() instanceof io.github.safedecimal.decayingaftermath.client.FieldInventoryScreen) {
            ci.cancel();
            return;
        }
        var player=Minecraft.getInstance().player;
        if(player==null||!ClientMedicalState.received()) return;
        BodyPart part=LimbState.arm(player.getMainArm()==HumanoidArm.LEFT,hand==InteractionHand.OFF_HAND);
        if(!ClientMedicalState.snapshot().part(part).limb().canGrip()) ci.cancel();
    }

    @Inject(method="submitArmWithItem",at=@At("HEAD"),cancellable=true)
    private void abjection$hideUnheldItem(PlayerRenderState state,FirstPersonHandsAndItemsRenderState renderState,
            float equip,float swing,InteractionHand hand,float partialTick,ItemStack stack,float height,
            PoseStack pose,SubmitNodeCollector collector,int light,CallbackInfo ci) {
        if(io.github.safedecimal.decayingaftermath.ragdola.RagWorld.live(Minecraft.getInstance().player)!=null ||
                Minecraft.getInstance().gui.screen() instanceof io.github.safedecimal.decayingaftermath.client.FieldInventoryScreen) {
            ci.cancel();
            return;
        }
        var player=Minecraft.getInstance().player;
        if(player==null||!ClientMedicalState.received()) return;
        BodyPart part=LimbState.arm(player.getMainArm()==HumanoidArm.LEFT,hand==InteractionHand.OFF_HAND);
        if(!ClientMedicalState.snapshot().part(part).limb().canGrip()) ci.cancel();
    }
}
