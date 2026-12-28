package io.github.safedecimal.decayingaftermath.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import static io.github.safedecimal.decayingaftermath.client.FieldLayout.CENTER;

/** The inspected entity owns the skin, equipment and medical layers on both field screens. */
final class FieldAvatar {
    private FieldAvatar() {}

    static void draw(GuiGraphicsExtractor g, FieldLayout view, AbstractClientPlayer player,
                     double x, double y, float turn, boolean pack, int mount) {
        if (player == null) return;
        var minecraft = Minecraft.getInstance();
        FieldArt.shadow(g,CENTER,205);
        var avatar=(AvatarRenderState)minecraft.getEntityRenderDispatcher().getRenderer(player)
                .createRenderState(player,1);
        avatar.shadowPieces.clear();avatar.nameTag=null;avatar.scoreText=null;avatar.outlineColor=0;
        avatar.bodyRot=180-turn;
        avatar.yRot=(float)Math.clamp((CENTER-x)*.048,-7,7);
        avatar.xRot=(float)Math.clamp((y-39)*.043,-5,7);
        avatar.walkAnimationSpeed=0;avatar.scale=1;avatar.isCrouching=false;
        avatar.rightHandItemState.clear();avatar.leftHandItemState.clear();
        avatar.setData(Backpack3dRenderer.HIGHLIGHT,pack);
        avatar.setData(BriefcaseRenderer.HIGHLIGHT,mount);
        g.entity(avatar,view.scale()*96/.9375f,new Vector3f(0,.9375f,0),
                new Quaternionf().rotateZ((float)Math.PI),new Quaternionf(),view.sx(CENTER-78),view.sy(4),
                view.sx(CENTER+78),view.sy(218));
        g.nextStratum();
    }
}
