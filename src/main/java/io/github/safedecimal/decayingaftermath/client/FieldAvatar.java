package io.github.safedecimal.decayingaftermath.client;

import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.item.ItemStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import static io.github.safedecimal.decayingaftermath.client.FieldLayout.CENTER;

/** The inspected entity owns the skin, equipment and medical layers on both field screens. */
final class FieldAvatar {
    static final RenderStateDataKey<Boolean> PREVIEW = RenderStateDataKey.create();
    private FieldAvatar() {}

    static void draw(GuiGraphicsExtractor g, FieldLayout view, AbstractClientPlayer player,
                     float turn, boolean pack, int mount) {
        if (player == null) return;
        var minecraft = Minecraft.getInstance();
        FieldArt.shadow(g,CENTER,205);
        var avatar=(AvatarRenderState)minecraft.getEntityRenderDispatcher().getRenderer(player)
                .createRenderState(player,1);
        avatar.shadowPieces.clear();avatar.nameTag=null;avatar.scoreText=null;avatar.outlineColor=0;
        idle(avatar,turn);
        avatar.setData(Backpack3dRenderer.HIGHLIGHT,pack);
        avatar.setData(BriefcaseRenderer.HIGHLIGHT,mount);
        g.entity(avatar,view.scale()*96/.9375f,new Vector3f(0,.9375f,0),
                new Quaternionf().rotateZ((float)Math.PI),new Quaternionf(),view.sx(CENTER-78),view.sy(4),
                view.sx(CENTER+78),view.sy(218));
        g.nextStratum();
    }

    // This is a fresh UI state. Keep the skin, equipment and vanilla idle clock.
    static void idle(AvatarRenderState avatar, float turn) {
        avatar.setData(PREVIEW,true);
        avatar.bodyRot=180-turn;
        avatar.xRot=avatar.yRot=avatar.walkAnimationSpeed=avatar.walkAnimationPos=0;
        avatar.scale=avatar.speedValue=1;
        avatar.pose=Pose.STANDING;
        avatar.bedOrientation=null;
        avatar.isCrouching=avatar.isPassenger=avatar.isUsingItem=avatar.isAutoSpinAttack=false;
        avatar.isVisuallySwimming=avatar.isFallFlying=avatar.shouldApplyFlyingYRot=false;
        avatar.isUpsideDown=avatar.isFullyFrozen=avatar.hasRedOverlay=false;
        avatar.isSpectator=avatar.isInvisible=avatar.isInvisibleToPlayer=false;
        avatar.deathTime=avatar.fallFlyingTimeInTicks=avatar.swimAmount=avatar.swingAnimation=0;
        avatar.capeFlap=avatar.capeLean=avatar.capeLean2=avatar.ticksUsingItem=0;
        avatar.rightArmPose=avatar.leftArmPose=HumanoidModel.ArmPose.EMPTY;
        avatar.rightHandItemStack=avatar.leftHandItemStack=ItemStack.EMPTY;
        avatar.rightHandItemState.clear();
        avatar.leftHandItemState.clear();
    }
}
