package io.github.safedecimal.decayingaftermath.client;

import com.mojang.blaze3d.vertex.PoseStack;
import io.github.safedecimal.decayingaftermath.anatomy.ModelRig;
import io.github.safedecimal.decayingaftermath.anatomy.Segment;
import io.github.safedecimal.decayingaftermath.client.mixin.LivingPoseAccess;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

/** Sample the actual client animation at the picking/debug partial tick. No render submissions. */
final class AnimatedMobPose {
    private AnimatedMobPose() {}

    @SuppressWarnings({"rawtypes","unchecked"})
    static List<Segment> sample(LivingEntity entity,float partial) {
        var client=Minecraft.getInstance();
        if (!client.isSameThread() || client.level!=entity.level()) return List.of();
        if (!(client.getEntityRenderDispatcher().getRenderer(entity) instanceof LivingEntityRenderer renderer))
            return List.of();
        var state=(LivingEntityRenderState)renderer.createRenderState(entity,partial);
        EntityModel model=renderer.getModel();
        if (renderer instanceof LivingPoseAccess.Ageable age)
            model=state.isBaby ? age.abjection$baby() : age.abjection$adult();
        var transform=(LivingPoseAccess)renderer;
        var pose=new PoseStack();
        if (state.bedOrientation!=null) {
            float shift=.1f-state.eyeHeight;
            pose.translate(shift*state.bedOrientation.getStepX(),0,shift*state.bedOrientation.getStepZ());
        }
        pose.scale(state.scale,state.scale,state.scale);
        transform.abjection$rotate(state,pose,state.bodyRot,state.scale);
        pose.scale(-1,-1,1);
        transform.abjection$scale(state,pose);
        pose.translate(0,-1.501f,0);
        var origin=new Vec3(state.x,state.y,state.z).add(renderer.getRenderOffset(state));
        try {
            model.setupAnim(state);
            return boxes(origin,model.root(),pose);
        } finally {
            model.resetPose();
        }
    }

    static List<Segment> boxes(Vec3 origin,ModelPart root,PoseStack pose) {
        var boxes=new ArrayList<ModelRig.Box>();
        root.visit(pose,(matrix,path,index,cube) -> {
            // Deformations (coats, fur) are in the vertices, outside the undeformed bounds.
            float x0=Float.POSITIVE_INFINITY,y0=x0,z0=x0,x1=-x0,y1=x1,z1=x1;
            for (var face:cube.polygons) if (face!=null) for (var v:face.vertices()) {
                x0=Math.min(x0,v.worldX()); y0=Math.min(y0,v.worldY()); z0=Math.min(z0,v.worldZ());
                x1=Math.max(x1,v.worldX()); y1=Math.max(y1,v.worldY()); z1=Math.max(z1,v.worldZ());
            }
            if (x0<=x1) boxes.add(new ModelRig.Box(path,index,new Matrix4f(matrix.pose()),
                    new Vec3(x0,y0,z0),new Vec3(x1,y1,z1)));
        });
        return ModelRig.segments(origin,boxes);
    }
}
