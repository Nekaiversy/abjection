package io.github.safedecimal.decayingaftermath.client;

import com.mojang.blaze3d.vertex.PoseStack;
import io.github.safedecimal.decayingaftermath.compat.MedicalVisualPayload;
import io.github.safedecimal.decayingaftermath.medical.BodyPart;
import io.github.safedecimal.decayingaftermath.ragdola.RagClient;
import io.github.safedecimal.decayingaftermath.ragdola.RagPlayerLayers;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.model.geom.*;
import net.minecraft.client.model.geom.builders.*;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.EquipmentAssetManager;
import net.minecraft.client.resources.model.EquipmentClientInfo.LayerType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.PlayerModelType;

/** Individual baked pieces use exactly the R15 skin strips. No mutable poses are shared by draws. */
public final class RagPlayerMesh {
    private static EquipmentAssetManager equipment;
    private static final Map<Key,Piece> PIECES=new HashMap<>();
    private static final Map<Integer,ModelPart> WRAPS=new HashMap<>();
    private record Key(String name,BodyPart part,boolean slim) {}
    private record Piece(ModelPart skin,ModelPart overlay,ModelPart armor,ModelPart leggings,
                         ModelPart band,ModelPart splint,RagPlayerLayers layers,int height) {}
    private RagPlayerMesh(){}
    public static void equipment(EquipmentAssetManager assets){equipment=assets;}

    private static ModelPart cube(int u,int v,int w,int h,int d,float inflate,boolean armor,boolean mirror){
        var mesh=new MeshDefinition();
        mesh.getRoot().addOrReplaceChild("part",CubeListBuilder.create().texOffs(u,v).mirror(mirror)
                .addBox(-w*.5f,-h*.5f,-d*.5f,w,h,d,new CubeDeformation(inflate)),PartPose.ZERO);
        return LayerDefinition.create(mesh,64,armor?32:64).bakeRoot();
    }
    private static Piece bake(Key key){
        BodyPart p=key.part;
        boolean head=p==BodyPart.HEAD,leg=p.isLeg(),arm=p.isArm(),left=p==BodyPart.LEFT_ARM||p==BodyPart.LEFT_LEG;
        var layers=RagPlayerLayers.of(key.name,p);
        int start=layers.start();
        int w=p.isLimb()?arm&&key.slim?3:4:8,d=head?8:4,h=head?8:start==10?2:start==6&&p.isLimb()?4:6;
        int u=head?0:arm?left?32:40:leg&&!left?0:16;
        int v=(head?0:left?48:16)+start;
        int outerU=head?32:arm?left?48:40:leg?0:16,outerV=(head?0:left?48:32)+start;
        int au=head||leg?0:arm?40:16,av=(head?0:16)+start;
        return new Piece(cube(u,v,w,h,d,0,false,false),cube(outerU,outerV,w,h,d,layers.overlay(),false,false),
                cube(au,av,arm?4:w,h,d,RagPlayerLayers.ARMOR,true,left),
                layers.leggings()?cube(au,av,w,h,d,RagPlayerLayers.LEGGINGS,true,left):null,
                p.isLimb()&&start==0?MedicalBodyVoxelLayer.buildTourniquet(-w*.5f,w,-2.75f):null,
                p.isLimb()&&start<10?MedicalBodyVoxelLayer.buildSplint(-w*.5f,w,-h*.5f,h):null,layers,h);
    }
    private record Pass(AvatarRenderState state,RagClient.Draw draw,PoseStack matrix,SubmitNodeCollector out,int alpha){
        void part(ModelPart mesh,Identifier texture,int rgb){
            out.submitModelPart(mesh,matrix,alpha<255?RenderTypes.entityTranslucent(texture):RenderTypes.entityCutout(texture),
                    state.lightCoords,OverlayTexture.NO_OVERLAY,null,(alpha<<24)|(rgb&0xffffff),state.outlineColor);
        }
        void armor(ModelPart mesh,EquipmentSlot slot){
            var item=draw.look().equipment().get(slot);
            if(item==null||equipment==null||mesh==null)return;
            var equippable=item.get(DataComponents.EQUIPPABLE);
            if(equippable==null||equippable.assetId().isEmpty())return;
            var type=slot==EquipmentSlot.LEGS?LayerType.HUMANOID_LEGGINGS:LayerType.HUMANOID;
            for(var layer:equipment.get(equippable.assetId().get()).getLayers(type)){
                int tint=-1;
                if(layer.dyeable().isPresent()){
                    var dye=item.get(DataComponents.DYED_COLOR);
                    if(dye==null&&layer.dyeable().get().colorWhenUndyed().isEmpty())continue;
                    tint=dye!=null?dye.rgb():layer.dyeable().get().colorWhenUndyed().get();
                }
                part(mesh,layer.getTextureLocation(type),tint);
            }
        }
        void care(Piece piece,BodyPart part,boolean slim){
            int flags=draw.look().care().get(part.ordinal());
            if(piece.layers.start()==0&&(flags&MedicalVisualPayload.FLAG_BANDAGED)!=0){
                int stage=MedicalBodyVoxelLayer.soakStage(flags);
                int key=part.ordinal()*6+(slim?3:0)+stage;
                var wrap=WRAPS.computeIfAbsent(key,k->MedicalBodyVoxelLayer.dressing(part,slim,stage,4));
                part(wrap,MedicalBodyVoxelLayer.ATLAS,-1);
            }
            if(piece.band!=null&&(flags&MedicalVisualPayload.FLAG_TOURNIQUET)!=0)
                part(piece.band,MedicalBodyVoxelLayer.ATLAS,-1);
            if(piece.splint!=null&&(flags&MedicalVisualPayload.FLAG_SPLINTED)!=0)
                part(piece.splint,MedicalBodyVoxelLayer.ATLAS,-1);
        }
    }
    public static void submit(AvatarRenderState state,RagClient.Draw draw,PoseStack matrix,SubmitNodeCollector out){
        if(draw.fade()<=0)return;
        boolean slim=state.skin.model()==PlayerModelType.SLIM;
        var texture=state.skin.body().texturePath();
        var pass=new Pass(state,draw,matrix,out,Math.round(255*draw.fade()));
        for(var s:draw.pose()){
            var part=s.part();
            if(draw.hideHead()&&part==BodyPart.HEAD)continue;
            Piece piece=PIECES.computeIfAbsent(new Key(s.name(),part,slim),RagPlayerMesh::bake);
            matrix.pushPose();
            matrix.translate(s.center().x-state.x,s.center().y-state.y,s.center().z-state.z);
            matrix.rotate(s.rotation());
            float scale=(float)(32*s.half().y/piece.height);
            matrix.scale(scale,-scale,-scale);
            pass.part(piece.skin,texture,draw.tint());
            if(piece.layers.visible(draw.look().mounts()))pass.part(piece.overlay,texture,draw.tint());
            pass.care(piece,part,slim);
            if(piece.layers.leggings())pass.armor(piece.leggings,EquipmentSlot.LEGS);
            if(piece.layers.armor()!=null)pass.armor(piece.armor,piece.layers.armor());
            if(piece.layers.start()==0&&(part.isLeg()||part==BodyPart.TORSO)){
                matrix.translate(0,-3f/16,0);
                if(part==BodyPart.TORSO&&(draw.look().mounts()&8)!=0)
                    pass.part(state.chestEquipment.isEmpty()?Backpack3dRenderer.PACK:Backpack3dRenderer.OVER_ARMOR,
                            Backpack3dRenderer.CANVAS,-1);
                if((draw.look().mounts()&7)!=0)BriefcaseRenderer.segment(s.name(),state,matrix,out);
            }
            matrix.popPose();
        }
    }
}
