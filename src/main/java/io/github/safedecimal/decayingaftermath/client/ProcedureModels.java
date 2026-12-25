package io.github.safedecimal.decayingaftermath.client;

import io.github.safedecimal.decayingaftermath.medical.BodyPart;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.*;
import net.minecraft.world.entity.player.PlayerSkin;
import net.minecraft.world.entity.player.PlayerModelType;
import java.util.HashMap;
import java.util.Map;

final class ProcedureModels {
    private ProcedureModels(){}
    private static final Map<Integer,ModelPart> parts=new HashMap<>();
    static ModelPart limb(BodyPart part,boolean slim) {
        return parts.computeIfAbsent(part.ordinal()*2+(slim?1:0),key->{
            var face=MinecraftBodyLayout.face(part,slim);
            int w=face.width(),h=face.height(),d=part==BodyPart.HEAD?8:4;
            var mesh=new MeshDefinition();
            var boxes=CubeListBuilder.create().texOffs(face.u()-d,face.v()-d)
                    .addBox(-w/2f,-h/2f,-d/2f,w,h,d)
                    .texOffs(face.outerU()-d,face.outerV()-d)
                    .addBox(-w/2f,-h/2f,-d/2f,w,h,d,new CubeDeformation(.2f));
            mesh.getRoot().addOrReplaceChild("skin",boxes,PartPose.ZERO);
            return LayerDefinition.create(mesh,64,64).bakeRoot();
        });
    }

    static final ModelPart ROLL=InventoryScene.bake(CubeListBuilder.create()
            .texOffs(32,64).addBox(-5,-6,-4,10,12,8)
            .texOffs(64,32).addBox(-6,-5,-4,12,10,8)
            .texOffs(32,64).addBox(-4,-4,-4.3f,8,8,1)
            .texOffs(32,32).addBox(-2,-2,-4.6f,4,4,1)
            .texOffs(64,32).addBox(4,0,-4,2,8,8));
    static final ModelPart BOTTLE=InventoryScene.bake(CubeListBuilder.create()
            .texOffs(32,96).addBox(-4,-4,-3,8,10,6)
            .texOffs(32,64).addBox(-4,-3,-3.3f,8,6,1)
            .texOffs(96,64).addBox(-1,-2,-3.6f,2,4,1)
            .texOffs(96,64).addBox(-2, -1,-3.6f,4,2,1)
            .texOffs(64,64).addBox(-2,-6,-2,4,2,4)
            .texOffs(32,64).addBox(-1,-8,-1,2,2,2));
    static final ModelPart NEEDLE=InventoryScene.bake(CubeListBuilder.create()
            .texOffs(64,32).addBox(-1.2f,-12,-1,2.4f,8,2)
            .texOffs(32,96).addBox(-.85f,-11,-1.1f,1.7f,6,1)
            .texOffs(0,96).addBox(-.5f,-15,-.5f,1,3,1)
            .texOffs(32,64).addBox(-1.6f,-16,-1,3.2f,1,2)
            .texOffs(32,64).addBox(-.15f,-4,-.15f,.3f,4,.3f));
    static final ModelPart BONE=InventoryScene.bake(CubeListBuilder.create()
            .texOffs(32,64).addBox(-5,-1,-1,10,2,2)
            .texOffs(64,32).addBox(-6,-2,-2,3,4,4)
            .texOffs(64,32).addBox(3,-2,-2,3,4,4));
    static final ModelPart STRAP=InventoryScene.bake(CubeListBuilder.create()
            .texOffs(32,32).addBox(-4,-1,-3,8,2,6)
            .texOffs(96,0).addBox(-1,-1,-3.5f,2,2,1));
    static final ModelPart SPLINT=InventoryScene.bake(CubeListBuilder.create()
            .texOffs(32,32).addBox(-3,-6,-1,2,12,2)
            .texOffs(32,32).addBox(1,-6,-1,2,12,2)
            .texOffs(0,32).addBox(-3,-4,-1.2f,6,1,1)
            .texOffs(0,32).addBox(-3,3,-1.2f,6,1,1));
    static final ModelPart BAR=InventoryScene.bake(CubeListBuilder.create().texOffs(0,64).addBox(-5,-.6f,-.6f,10,1.2f,1.2f));
    static final ModelPart WOUND=InventoryScene.bake(CubeListBuilder.create().texOffs(96,64).addBox(-1,-.5f,-.25f,2,1,.5f));
    static final ModelPart DROPLET=InventoryScene.bake(CubeListBuilder.create().texOffs(32,96).addBox(-.5f,-.5f,-.5f,1,1,1));

    static void subject(InventoryScene.Group group,BodyPart part,PlayerSkin skin,boolean horizontal,
                        double centerY,float yaw,float turns) {
        if(skin==null)return;
        boolean slim=skin.model()==PlayerModelType.SLIM;
        float roll=horizontal?-90:0;
        float size=part==BodyPart.HEAD?160:136;
        group.model(limb(part,slim),skin.body().texturePath(),128,centerY,0,size,-8,yaw,roll);
        if(turns<=0)return;
        int width=MinecraftBodyLayout.face(part,slim).width(),depth=part==BodyPart.HEAD?8:4;
        int strips=Math.min(48,(int)Math.ceil(turns*4));
        // Four faces per turn, advancing along the limb. The skin occludes the far side.
        var wraps=parts.computeIfAbsent(1000+width*10000+depth*100+strips,key->{
            var boxes=CubeListBuilder.create();
            float w=width/2f+.27f,d=depth/2f+.27f;
            for(int n=0;n<strips;n++) {
                float y=-2.75f+n*.09f;
                boxes.texOffs(n%8<4?32:64,n%8<4?64:32);
                float r=.12f+n*.004f;
                switch(n%4) {
                    case 0 -> boxes.addBox(-w-r,y,-d-r,2*w+2*r,1.3f,r);
                    case 1 -> boxes.addBox(w,y,-d-r,r,1.3f,2*d+2*r);
                    case 2 -> boxes.addBox(-w-r,y,d,2*w+2*r,1.3f,r);
                    case 3 -> boxes.addBox(-w-r,y,-d-r,r,1.3f,2*d+2*r);
                }
            }
            return InventoryScene.bake(boxes);
        });
        group.model(wraps,Backpack3dRenderer.ATLAS,128,centerY,0,size,-8,yaw,roll);
    }
}
