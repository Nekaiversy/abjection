package io.github.safedecimal.decayingaftermath.ragdola;

import com.mojang.authlib.GameProfile;
import io.github.safedecimal.decayingaftermath.anatomy.Segment;
import io.github.safedecimal.decayingaftermath.client.BriefcaseRenderer;
import io.github.safedecimal.decayingaftermath.medical.SurvivalItems;
import java.util.*;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.*;
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelExtractionEvents;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.player.PlayerSkin;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.*;

public final class RagClient {
    public record Draw(List<Segment> pose, RagBody.Appearance look, float fade, boolean hideHead, int tint) {
        public Draw(List<Segment> pose, RagBody.Appearance look, float fade, boolean hideHead) {
            this(pose,look,fade,hideHead,0xffffff);
        }
    }
    public static final RenderStateDataKey<Draw> DRAW = RenderStateDataKey.create();
    public static final RenderStateDataKey<List<Segment>> INJURED = RenderStateDataKey.create();
    public static final RenderStateDataKey<UUID> IDENTITY = RenderStateDataKey.create();
    private record Proxy(RagBody.Appearance look, LivingEntity entity) {}
    private static final Map<Integer,Proxy> proxies = new HashMap<>();
    private static int nextProxyId = -22_000_000;
    private static ClientLevel level;
    private static boolean jump,attack,following,dragging;
    private static int dragTicks;
    private RagClient(){}

    private static void use(ClientLevel next) {
        if(level==next)return;
        RagWorld.clear(level);
        level=next; proxies.clear();
        jump=attack=following=dragging=false;
    }
    public static void register(){
        ClientPlayConnectionEvents.DISCONNECT.register((connection,mc)->use(null));
        ClientPlayNetworking.registerGlobalReceiver(RagFrame.TYPE,(frame,ctx)->ctx.client().execute(()->{
            use(ctx.client().level);
            RagWorld.receive(level,frame);
        }));
        ClientTickEvents.END_CLIENT_TICK.register(mc->{
            use(mc.level);
            if(level==null||mc.player==null)return;
            RagWorld.clientTick(level);
            var me=mc.player;
            var body=RagWorld.live(me);
            if(body!=null)RagWorld.follow(me,body);
            else if(following)me.refreshDimensions();
            following=body!=null;
            boolean up=mc.options.keyJump.isDown(),hit=mc.options.keyAttack.isDown();
            if(mc.gui.screen()==null&&me.isAlive()&&!me.isSpectator()){
                if(body!=null&&up&&!jump)ClientPlayNetworking.send(new RagWorld.Intent(RagWorld.Intent.STAND));
                if(body==null&&hit&&!attack&&aiming(mc))ClientPlayNetworking.send(new RagWorld.Intent(RagWorld.Intent.PUNCH));
            }
            if(dragging) {
                if(!mc.options.keyUse.isDown()||mc.gui.screen()!=null||body!=null||!me.isAlive()||me.isSpectator()) {
                    ClientPlayNetworking.send(new RagWorld.Intent(RagWorld.Intent.RELEASE));
                    dragging=false;
                } else if(++dragTicks%5==0)ClientPlayNetworking.send(new RagWorld.Intent(RagWorld.Intent.HOLD));
            }
            jump=up;attack=hit;
            if(!proxies.isEmpty()){
                Set<Integer> present=new HashSet<>();
                for(var b:RagWorld.bodies(level))present.add(b.id());
                proxies.keySet().retainAll(present);
            }
        });
        LevelExtractionEvents.END_EXTRACTION.register(ctx->extract(Minecraft.getInstance(),
                ctx.levelState().entityRenderStates,ctx.deltaTracker().getGameTimeDeltaPartialTick(false)));
    }
    public static boolean startDrag(Minecraft mc) {
        if(mc.player==null||level==null||level!=mc.level||mc.gui.screen()!=null||!mc.player.isAlive()
                ||mc.player.isSpectator()||RagWorld.live(mc.player)!=null
                ||!ClientPlayNetworking.canSend(RagWorld.Intent.TYPE))return false;
        if(dragging)return true;
        if(!aiming(mc))return false;
        dragging=true;
        dragTicks=0;
        ClientPlayNetworking.send(new RagWorld.Intent(RagWorld.Intent.GRAB));
        return true;
    }

    private static boolean aiming(Minecraft mc) {
        var p=mc.player;
        Vec3 eye=p.getEyePosition();
        double range=p.entityInteractionRange();
        if(mc.hitResult!=null&&mc.hitResult.getType()!=HitResult.Type.MISS)
            range=Math.min(range,eye.distanceTo(mc.hitResult.getLocation()));
        Vec3 ray=p.getLookAngle().scale(range);
        // This runs only on the attack edge. A moving body can already be outside its
        // displayed bounds in the simulation grid. The server still verifies range and walls.
        for(var body:RagWorld.bodies(level))
            if(body.dead())for(var s:body.visiblePose())if(s.intersect(eye,ray,1)<=1)return true;
        return false;
    }
    public static Vec3 camera(Minecraft mc,DeltaTracker delta){
        var me=mc.player;
        var b=RagWorld.live(me);
        if(b==null||me!=mc.getCameraEntity())return null;
        var pose=b.renderPose(mc.level.getGameTime(),delta.getGameTimeDeltaPartialTick(false));
        var type=mc.options.getCameraType();
        if(type.isFirstPerson()){
            for(var s:pose)if(s.name().equals("head"))return s.center().add(0,s.half().y*.22,0);
        }
        Vec3 at=pose.getFirst().center().add(0,.14,0);
        Vec3 v=me.getViewVector(delta.getGameTimeDeltaPartialTick(false)).scale(type.isMirrored()?4:-4);
        // Keep all four corners of the third-person near plane clear of blocks.
        double distance=4;
        for(int i=0;i<8;i++){
            Vec3 start=at.add((i&1)==0?-.1:.1,(i&2)==0?-.1:.1,(i&4)==0?-.1:.1);
            var hit=mc.level.clip(new ClipContext(start,start.add(v),ClipContext.Block.VISUAL,ClipContext.Fluid.NONE,me));
            if(hit.getType()!=HitResult.Type.MISS)distance=Math.min(distance,Math.max(0,start.distanceTo(hit.getLocation())-.08));
        }
        return at.add(v.scale(distance*.25));
    }

    // ClientLevel leaves IDs at zero until a spawn packet arrives. Detached copies never receive one.
    private static void assignProxyId(LivingEntity entity) {
        var parts = entity instanceof EnderDragon dragon ? dragon.getSubEntities() : null;
        int count = parts == null ? 1 : 1 + parts.length;
        // Dragon parts occupy the consecutive IDs immediately above their parent.
        int free = 0;
        while (free < count) {
            free = level.getEntity(nextProxyId--) == null ? free + 1 : 0;
        }
        int base = nextProxyId + 1;
        entity.setId(base);
        if (parts != null) for (int i = 0; i < parts.length; i++) parts[i].setId(base + i + 1);
    }

    // A detached entity is used only to resolve the original renderer, texture variant and layers.
    // Never add it to the level: the server alone owns death, drops and experience.
    private static LivingEntity proxy(Minecraft mc,RagBody body) {
        var look=body.appearance();
        var cached=proxies.get(body.id());
        if(cached!=null&&cached.look==look)return cached.entity;
        LivingEntity e;
        if(look.player()){
            var info=mc.getConnection()==null?null:mc.getConnection().getPlayerInfo(look.owner());
            var profile=info==null?new GameProfile(look.owner(),"Ragdoll"):info.getProfile();
            e=new RemotePlayer(level,profile){
                @Override public GameType gameMode(){return GameType.SURVIVAL;}
                @Override public PlayerSkin getSkin(){return info==null?DefaultPlayerSkin.get(look.owner()):info.getSkin();}
            };
        }else {
            var type=BuiltInRegistries.ENTITY_TYPE.getValue(look.type());
            if(type==null||!(type.create(level,EntitySpawnReason.LOAD) instanceof LivingEntity mob))return null;
            e=mob;
        }
        assignProxyId(e);
        if(!look.player()){
            e.setUUID(look.owner());
            if(!look.variant().isEmpty())e.getEntityData().assignValues(look.variant());
            e.setPose(Pose.STANDING);
            e.setHealth(e.getMaxHealth());
        }
        look.equipment().forEach((slot,item)->e.setItemSlot(slot,item.copy()));
        proxies.put(body.id(),new Proxy(look,e));
        return e;
    }

    private static void extract(Minecraft mc,List<EntityRenderState> states,float partial){
        if(level==null||level!=mc.level||mc.player==null||RagWorld.bodies(level).isEmpty())return;
        var camera=mc.gameRenderer.mainCamera();
        Set<UUID> hidden=new HashSet<>();
        long now=level.getGameTime();
        int original=states.size();
        for(var b:RagWorld.bodies(level)){
            var look=b.appearance();
            var source=level.getEntity(look.entity());
            if(!look.fragment()&&source!=null&&source.getUUID().equals(b.owner())&&(!b.dead()||!source.isAlive()||source.isSpectator()))
                hidden.add(b.owner());
            if(!camera.getCullFrustum().isVisible(b.bounds().inflate(1.4)))continue;
            var proxy=proxy(mc,b);
            if(proxy==null)continue;
            var pose=b.renderPose(now,partial);
            var center=pose.getFirst().center();
            proxy.setPos(center);proxy.setOldPosAndRot();
            var state=mc.getEntityRenderDispatcher().extractEntity(proxy,partial);
            state.nameTag=null;state.scoreText=null;state.shadowPieces.clear();state.shadowRadius=0;
            state.x=center.x;state.y=center.y;state.z=center.z;
            if(state instanceof AvatarRenderState avatar){
                avatar.isSpectator=false;
                BriefcaseRenderer.extract(avatar,look.mounts(),SurvivalItems.GMAN_BRIEFCASE);
            }
            boolean hide=!b.dead()&&b.owner().equals(mc.player.getUUID())&&mc.options.getCameraType().isFirstPerson();
            state.setData(DRAW,new Draw(pose,look,b.opacity(now,partial),hide));
            states.add(state);
        }
        if(!hidden.isEmpty())states.subList(0,original).removeIf(state->hidden.contains(state.getData(IDENTITY)));
    }
}
