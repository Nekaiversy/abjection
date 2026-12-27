package io.github.safedecimal.decayingaftermath.client;

import com.mojang.authlib.GameProfile;
import io.github.safedecimal.decayingaftermath.afterlife.AshPlain;
import io.github.safedecimal.decayingaftermath.afterlife.EchoPose;
import io.github.safedecimal.decayingaftermath.anatomy.Segment;
import io.github.safedecimal.decayingaftermath.compat.MedicalVisualPayload;
import io.github.safedecimal.decayingaftermath.medical.AftermathPolicy;
import io.github.safedecimal.decayingaftermath.ragdola.RagBody;
import io.github.safedecimal.decayingaftermath.ragdola.RagClient;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.PlayerSkin;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Render-only bodies. No ticking entities, extra names in the player list, loot, XP or server physics. */
final class AftermathCorpse {
    private static final Map<AshPlain.Site,Figure> figures=new HashMap<>();
    private static ClientLevel level;
    private static int id=-26_000_000, visible;
    private static Figure fallen, soul;
    private record Figure(RemotePlayer model,RagBody.Appearance look,Vec3 center,List<Segment> pose) {}
    private AftermathCorpse() {}

    static void clear() { level=null; figures.clear(); fallen=soul=null; visible=0; }
    static int visible() { return visible; }

    private static Figure create(Vec3 at,int seed,boolean own) {
        var player=Minecraft.getInstance().player;
        UUID owner=own?player.getUUID():new UUID(((long)seed<<32)^0x847bb73L,seed*0x73d07df7L);
        PlayerSkin skin=own?player.getSkin():DefaultPlayerSkin.get(owner);
        var model=new RemotePlayer(level,new GameProfile(owner,"Echo")) {
            @Override public GameType gameMode() { return GameType.SURVIVAL; }
            @Override public PlayerSkin getSkin() { return skin; }
        };
        model.setId(id--);
        model.setPos(at); model.setOldPosAndRot();
        var look=new RagBody.Appearance(owner,model.getId(),Identifier.withDefaultNamespace("player"),true,true,
                0x7f0,MedicalVisualPayload.ZERO_FLAGS,Map.of(),List.of());
        return new Figure(model,look,at,EchoPose.pose(at,own?3.14f:seed%628*.01f,0,seed));
    }

    static void extract(Minecraft mc,List<EntityRenderState> states,float partial) {
        if(level!=mc.level) clear();
        visible=0;
        if(mc.player==null || !AshPlain.contains(mc.level)) return;
        level=mc.level;
        var camera=mc.gameRenderer.mainCamera();
        var eye=camera.position();
        int cx=(int)Math.floor(eye.x/8),cz=(int)Math.floor(eye.z/8);
        figures.keySet().removeIf(s->Math.abs(s.x()-eye.x)>43 || Math.abs(s.z()-eye.z)>43);
        for(int i=cx-4;i<=cx+4;i++) for(int j=cz-4;j<=cz+4;j++) {
            var s=AshPlain.site(i,j);
            if(s==null || !s.body() || !level.hasChunk(s.x()>>4,s.z()>>4)) continue;
            var at=new Vec3(s.x()+.5,AshPlain.height(s.x(),s.z()),s.z()+.5);
            double distance=at.distanceToSqr(eye);
            if(distance>=1024 || !camera.getCullFrustum().isVisible(AABB.ofSize(at,2.5,1.2,2.5))) continue;
            var f=figures.computeIfAbsent(s,key->create(at,key.variant(),false));
            float opacity=(float)Math.min(1,(1024-distance)/230);
            draw(mc,states,f,f.pose(),opacity,(s.variant()&8)==0?0x94816e:0x797676,false,partial);
            visible++;
        }
        if(!AftermathClient.directing()) { fallen=soul=null; return; }
        var at=AftermathClient.bodyPosition();
        if(fallen==null || !fallen.center().equals(at)) {
            fallen=create(at,731,true);
            soul=create(at,731,true);
        }
        double t=AftermathClient.sceneSeconds(partial);
        draw(mc,states,fallen,fallen.pose(),1,0xc4b8ab,false,partial);
        if(t>1) {
            float alpha=(float)(AftermathPolicy.smooth((t-1)/1.8)*.63);
            draw(mc,states,soul,EchoPose.pose(at,3.14f,AftermathPolicy.rise(t),731),alpha,0xb5f5ff,true,partial);
        }
    }

    private static void draw(Minecraft mc,List<EntityRenderState> states,Figure figure,List<Segment> pose,
                             float alpha,int tint,boolean luminous,float partial) {
        var at=pose.getFirst().center();
        figure.model().setPos(at); figure.model().setOldPosAndRot();
        var state=mc.getEntityRenderDispatcher().extractEntity(figure.model(),partial);
        if(!(state instanceof AvatarRenderState avatar)) return;
        avatar.isSpectator=false;
        avatar.nameTag=null; avatar.scoreText=null; avatar.shadowPieces.clear(); avatar.shadowRadius=0;
        avatar.x=at.x; avatar.y=at.y; avatar.z=at.z;
        if(luminous) avatar.lightCoords=0x00f000f0;
        avatar.setData(RagClient.DRAW,new RagClient.Draw(pose,figure.look(),alpha,false,tint));
        states.add(avatar);
    }
}
