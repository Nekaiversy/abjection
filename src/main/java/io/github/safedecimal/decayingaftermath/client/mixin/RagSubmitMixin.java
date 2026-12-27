package io.github.safedecimal.decayingaftermath.client.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import io.github.safedecimal.decayingaftermath.client.RagMobMesh;
import io.github.safedecimal.decayingaftermath.client.RagPlayerMesh;
import io.github.safedecimal.decayingaftermath.ragdola.RagClient;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(EntityRenderDispatcher.class)
public abstract class RagSubmitMixin {
    @Inject(method="submit",at=@At("HEAD"),cancellable=true)
    private void abjection$submit(EntityRenderState state, CameraRenderState camera, double x,double y,double z,
                                  PoseStack matrix, SubmitNodeCollector out, CallbackInfo ci){
        var draw=state.getData(RagClient.DRAW);
        var injured=state.getData(RagClient.INJURED);
        if(draw==null && injured==null)return;
        matrix.pushPose();
        matrix.translate(x,y,z);
        if (draw==null) {
            if (RagMobMesh.submit(state,injured,matrix,out,1)) ci.cancel();
        }else if(draw.look().player()&&state instanceof AvatarRenderState player){
            RagPlayerMesh.submit(player,draw,matrix,out);
            ci.cancel();
        }else if(RagMobMesh.submit(state,draw.pose(),matrix,out,draw.fade(),draw.look())) ci.cancel();
        matrix.popPose();
    }
}
