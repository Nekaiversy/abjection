package io.github.safedecimal.decayingaftermath.client;

import com.mojang.blaze3d.vertex.PoseStack;
import io.github.safedecimal.decayingaftermath.compat.ClientMedicalVisuals;
import io.github.safedecimal.decayingaftermath.compat.MedicalVisualPayload;
import io.github.safedecimal.decayingaftermath.medical.BodyPart;
import io.github.safedecimal.decayingaftermath.medical.LimbState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;

import java.util.EnumMap;

/** Fifteen skin-textured bones with independent elbow and knee hinges. */
public final class R15BodyLayer extends RenderLayer<AvatarRenderState,PlayerModel> {
    private static final Geometry WIDE=geometry(false), SLIM=geometry(true);
    private final boolean slim;

    public R15BodyLayer(RenderLayerParent<AvatarRenderState,PlayerModel> parent,boolean slim) {
        super(parent);
        this.slim=slim;
    }

    @Override public void submit(PoseStack pose,SubmitNodeCollector collector,int light,
            AvatarRenderState state,float yRot,float xRot) {
        if(state.isInvisible||state.isSpectator) return;
        var client=Minecraft.getInstance();
        if(client.level==null) return;
        Entity entity=client.level.getEntity(state.id);
        if(!(entity instanceof LivingEntity living)) return;
        var visual=ClientMedicalVisuals.forLiving(living);
        if(visual==null) return;
        Geometry geo=slim?SLIM:WIDE;
        PlayerModel model=getParentModel();
        Identifier skin=state.skin.body().texturePath();
        var render=RenderTypes.entityCutout(skin);

        pose.pushPose();
        model.body.translateAndRotate(pose);
        geo.body.getChild("upper").getChild("outer").visible=state.showJacket;
        geo.body.getChild("lower").getChild("outer").visible=state.showJacket;
        draw(geo.body,pose,collector,render,light);
        pose.popPose();

        for(BodyPart part:BodyPart.values()) {
            if(!part.isLimb()) continue;
            LimbState anatomy=MedicalVisualPayload.limb(visual.flags(part.ordinal()));
            if(anatomy.retained()==0) continue;
            ModelPart anchor=switch(part) {
                case LEFT_ARM -> model.leftArm; case RIGHT_ARM -> model.rightArm;
                case LEFT_LEG -> model.leftLeg; case RIGHT_LEG -> model.rightLeg;
                default -> throw new IllegalStateException();
            };
            ModelPart segments=geo.limbs.get(part);
            segments.resetPose();
            ModelPart upper=segments.getChild("upper");
            ModelPart lower=upper.getChild("lower");
            ModelPart end=lower.getChild("end");
            lower.resetPose(); // Geometry is reused across players.
            lower.visible=anatomy.retained()>=2;
            end.visible=anatomy.retained()>=3;
            boolean outer=part.isArm()
                    ? part==BodyPart.LEFT_ARM?state.showLeftSleeve:state.showRightSleeve
                    : part==BodyPart.LEFT_LEG?state.showLeftPants:state.showRightPants;
            upper.getChild("outer").visible=outer;
            lower.getChild("outer").visible=outer;
            end.getChild("outer").visible=outer;
            int injuries=anatomy.fractures();
            if((injuries&LimbState.JOINT)!=0 && !Boolean.TRUE.equals(state.getData(FieldAvatar.PREVIEW))) {
                lower.xRot=part.isArm() ? -.85f : .75f;
                lower.zRot=part==BodyPart.LEFT_ARM || part==BodyPart.RIGHT_LEG ? -.18f : .18f;
            }
            pose.pushPose();
            anchor.translateAndRotate(pose);
            // Match MedicalBodyVoxelLayer: the vanilla shoulder pivot is inset from
            // the arm centre. Translate the entire chain, including the elbow hinge.
            if (part.isArm()) {
                float offset = (slim ? .5f : 1f) / 16;
                pose.translate(part==BodyPart.LEFT_ARM ? offset : -offset,0,0);
            }
            draw(segments,pose,collector,render,light);
            pose.popPose();
        }
    }

    private static void draw(ModelPart part,PoseStack pose,SubmitNodeCollector collector,
            net.minecraft.client.renderer.rendertype.RenderType type,int light) {
        collector.submitModelPart(part,pose,type,light,OverlayTexture.NO_OVERLAY,null);
    }

    private static Geometry geometry(boolean slim) {
        int arm=slim?3:4; float x=slim?-1.5f:-2f;
        MeshDefinition mesh=new MeshDefinition();
        PartDefinition root=mesh.getRoot();
        PartDefinition body=root.addOrReplaceChild("torso",CubeListBuilder.create(),PartPose.ZERO);
        PartDefinition upperBody=body.addOrReplaceChild("upper",CubeListBuilder.create().texOffs(16,16)
                .addBox(-4,0,-2,8,6,4),PartPose.ZERO);
        upperBody.addOrReplaceChild("outer",CubeListBuilder.create().texOffs(16,32)
                .addBox(-4,0,-2,8,6,4,new CubeDeformation(.25f)),PartPose.ZERO);
        PartDefinition lowerBody=body.addOrReplaceChild("lower",CubeListBuilder.create().texOffs(16,22)
                .addBox(-4,0,-2,8,6,4),PartPose.offset(0,6,0));
        lowerBody.addOrReplaceChild("outer",CubeListBuilder.create().texOffs(16,38)
                .addBox(-4,0,-2,8,6,4,new CubeDeformation(.25f)),PartPose.ZERO);

        var limbParts=new EnumMap<BodyPart,ModelPart>(BodyPart.class);
        addLimb(root,BodyPart.RIGHT_ARM,40,16,40,32,x,arm);
        addLimb(root,BodyPart.LEFT_ARM,32,48,48,48,x,arm);
        addLimb(root,BodyPart.RIGHT_LEG,0,16,0,32,-2,4);
        addLimb(root,BodyPart.LEFT_LEG,16,48,0,48,-2,4);
        var baked=LayerDefinition.create(mesh,64,64).bakeRoot();
        for(BodyPart part:BodyPart.values())
            if(part.isLimb()) limbParts.put(part,baked.getChild(part.name().toLowerCase(java.util.Locale.ROOT)));
        return new Geometry(baked.getChild("torso"),limbParts);
    }

    private static void addLimb(PartDefinition root,BodyPart part,int u,int v,int outerU,int outerV,float x,int width) {
        float top=part.isArm() ? -2 : 0;
        PartDefinition limb=root.addOrReplaceChild(part.name().toLowerCase(java.util.Locale.ROOT),
                CubeListBuilder.create(),PartPose.ZERO);
        PartDefinition upper=limb.addOrReplaceChild("upper",CubeListBuilder.create().texOffs(u,v)
                .addBox(x,top,-2,width,6,4),PartPose.ZERO);
        upper.addOrReplaceChild("outer",CubeListBuilder.create().texOffs(outerU,outerV)
                .addBox(x,top,-2,width,6,4,new CubeDeformation(.25f)),PartPose.ZERO);
        PartDefinition lower=upper.addOrReplaceChild("lower",CubeListBuilder.create().texOffs(u,v+6)
                .addBox(x,0,-2,width,4,4),PartPose.offset(0,top+6,0));
        lower.addOrReplaceChild("outer",CubeListBuilder.create().texOffs(outerU,outerV+6)
                .addBox(x,0,-2,width,4,4,new CubeDeformation(.25f)),PartPose.ZERO);
        PartDefinition end=lower.addOrReplaceChild("end",CubeListBuilder.create().texOffs(u,v+10)
                .addBox(x,0,-2,width,2,4),PartPose.offset(0,4,0));
        end.addOrReplaceChild("outer",CubeListBuilder.create().texOffs(outerU,outerV+10)
                .addBox(x,0,-2,width,2,4,new CubeDeformation(.25f)),PartPose.ZERO);
    }

    private record Geometry(ModelPart body,EnumMap<BodyPart,ModelPart> limbs) {}
}
