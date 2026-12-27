package io.github.safedecimal.decayingaftermath.client.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.PoseStack;
import io.github.safedecimal.decayingaftermath.client.RagMobMesh;
import io.github.safedecimal.decayingaftermath.client.RagPlayerMesh;
import io.github.safedecimal.decayingaftermath.ragdola.RagClient;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(EntityRenderDispatcher.class)
public abstract class RagSubmitMixin {
    // Leave the dispatcher intact. ETF mounts the entity context there and tears
    // it down on return. Cancelling at HEAD bypassed one or both operations.
    @WrapOperation(method="submit", at=@At(value="INVOKE", target=
            "Lnet/minecraft/client/renderer/entity/EntityRenderer;submit(Lnet/minecraft/client/renderer/entity/state/EntityRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/level/CameraRenderState;)V"))
    private void abjection$submit(EntityRenderer<?,?> renderer, EntityRenderState state, PoseStack matrix,
                                  SubmitNodeCollector out, CameraRenderState camera, Operation<Void> original,
                                  @Local(ordinal=0) Vec3 offset) {
        var draw=state.getData(RagClient.DRAW);
        var injured=state.getData(RagClient.INJURED);
        if (draw==null && injured==null) {
            original.call(renderer,state,matrix,out,camera);
            return;
        }
        matrix.pushPose();
        try {
            // Segment centres are already in world space, including any riding offset.
            matrix.translate(-offset.x,-offset.y,-offset.z);
            if (draw!=null && draw.look().player() && state instanceof AvatarRenderState player) {
                RagPlayerMesh.submit(player,draw,matrix,out);
                return;
            }
            var pose=draw==null?injured:draw.pose();
            if (RagMobMesh.submit(state,pose,matrix,out,draw==null?1:draw.fade(),
                    draw==null?null:draw.look(),renderer,
                    storage->original.call(renderer,state,new PoseStack(),storage,camera))) return;

            // A custom renderer might not submit any EntityModel at all. Follow
            // the simulated torso instead of drawing a standing proxy at its centre.
            if (draw!=null) {
                if (draw.look().fragment() || pose.isEmpty()) return;
                var root=pose.getFirst();
                matrix.translate(root.center().x-state.x,root.center().y-state.y,root.center().z-state.z);
                matrix.rotate(root.rotation());
                matrix.translate(0,-state.boundingBoxHeight*.5,0);
            } else matrix.translate(offset.x,offset.y,offset.z);
            original.call(renderer,state,matrix,out,camera);
        } finally {
            matrix.popPose();
        }
    }
}
