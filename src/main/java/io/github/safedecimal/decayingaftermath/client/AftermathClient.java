package io.github.safedecimal.decayingaftermath.client;

import io.github.safedecimal.decayingaftermath.afterlife.AshPlain;
import io.github.safedecimal.decayingaftermath.medical.AftermathPolicy;
import io.github.safedecimal.decayingaftermath.medical.AftermathPolicy.Phase;
import io.github.safedecimal.decayingaftermath.network.AftermathPayload;
import io.github.safedecimal.decayingaftermath.network.DeathBlackoutPayload;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.Style;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

public final class AftermathClient {
    private static final Style TIMER_FONT=Style.EMPTY.withFont(new FontDescription.Resource(MedicalClient.id("aftermath_thin")));
    private static AftermathPayload state=AftermathPayload.NONE;
    private static boolean supported;
    private static int localTicks, sinceSync;
    private static CameraType previousCamera;
    private static MedicalMusicSound music;
    private static DeathBlackout blackout;

    private AftermathClient() {}
    public static void register() {
        ClientPlayNetworking.registerGlobalReceiver(DeathBlackoutPayload.TYPE,(payload,ctx)->
                ctx.client().execute(()->beginBlackout(payload)));
        ClientPlayNetworking.registerGlobalReceiver(AftermathPayload.TYPE,
                (payload,ctx)->ctx.client().execute(()->receive(payload)));
        ClientTickEvents.END_CLIENT_TICK.register(AftermathClient::tick);
        ClientPlayConnectionEvents.DISCONNECT.register((handler,client)->{
            reset(client);
            supported=false;
        });
    }

    private static void beginBlackout(DeathBlackoutPayload payload) {
        if(state.token()==payload.token() && active()) return;
        receive(new AftermathPayload(Phase.BLACKOUT,false,0,payload.token()));
        var client=Minecraft.getInstance();
        client.getMusicManager().stopPlaying();
        client.getSoundManager().stop();
        blackout=new DeathBlackout(payload);
    }

    private static void receive(AftermathPayload next) {
        if(next.remainingTicks()<0 || next.remainingTicks()>72000) return;
        Minecraft client=Minecraft.getInstance();
        supported=true;
        if(next.phase()==Phase.INACTIVE) { reset(client); return; }
        boolean changed=state.token()!=next.token() || state.phase()!=next.phase();
        if(changed) {
            stopBlackout();
            localTicks=0;
            if(next.phase().cinematic()) {
                if(previousCamera==null) previousCamera=client.options.getCameraType();
                client.options.setCameraType(CameraType.FIRST_PERSON);
            } else restoreCamera(client);
            if(next.phase().inAsh()) client.getMusicManager().stopPlaying();
            if(client.gui.screen() instanceof DeathScreen) client.gui.setScreen(null);
        }
        state=next;
        sinceSync=0;
        if(!depression()) stopMusic();
    }
    public static Phase phase() { return state.phase(); }
    public static boolean blackedOut() { return blackout!=null; }
    public static boolean active() { return state.phase().inAsh() || state.phase().cinematic(); }
    public static boolean spirit() { return state.phase()==Phase.SPIRIT; }
    public static boolean depression() { return state.phase().inAsh() && state.depression(); }
    public static boolean locked() { return state.phase().cinematic(); }
    public static boolean directing() {
        return state.phase()==Phase.DEPARTURE && AshPlain.contains(Minecraft.getInstance().level);
    }
    public static boolean suppressDeathScreen() { return supported || active(); }
    public static double remainingSeconds() {
        return Math.max(0,(state.remainingTicks()-Math.min(sinceSync,state.phase().cinematic()?5:19))/20d);
    }
    public static double sceneSeconds(float partial) {
        int total=state.phase()==Phase.DEPARTURE?AftermathPolicy.DEPARTURE_TICKS:AftermathPolicy.THOUGHT_TICKS;
        return Math.max(0,total/20d-remainingSeconds()+partial/20d);
    }
    public static String currentMusic() {
        if(blackout!=null) return "death_music";
        return music==null?"none":music.getIdentifier().getPath();
    }
    public static Vec3 bodyPosition() { return AshPlain.arrival(state.token()); }

    private static void tick(Minecraft client) {
        if(client.player==null || client.level==null || !active()) return;
        if(client.gui.screen() instanceof DeathScreen) client.gui.setScreen(null);
        if(client.isPaused()) return;
        if(locked()) {
            if (client.getCameraEntity()!=client.player) client.setCameraEntity(client.player);
            client.player.setDeltaMovement(Vec3.ZERO);
            if(client.player.input!=null) client.player.input.keyPresses=Input.EMPTY;
        }
        if(blackout!=null) {
            blackout.tick(client);
            return;
        }
        if(!inScene(client)) return;
        localTicks++;
        sinceSync++;
        if(depression()) {
            if(music==null) music=MedicalMusicSound.start("afterlife_depression",true,0);
            music.fadeTo(.62f,.05);
            if(music.finished(.05)) stopMusic();
        }
        if(guiding(client) && localTicks%3==0) {
            Vec3 from=client.player.position();
            var path=AshPlain.toArch(from);
            if(!path.arrived()) {
                // A short travelling line, local to the player asking for directions.
                for(double step=1.25+(localTicks%18)/9.;step<Math.min(13,path.distance());step+=2) {
                    var light=path.spark(from,step);
                    client.level.addParticle(ParticleTypes.SOUL_FIRE_FLAME,light.x,light.y,light.z,
                            path.dx()*.055,.012,path.dz()*.055);
                }
            }
        }
        if(directing()) {
            double t=sceneSeconds(0), lift=AftermathPolicy.rise(t);
            if(t>1.2 && t<7.6) {
                var at=bodyPosition();
                for(int i=0;i<2;i++) {
                    double angle=localTicks*.14+i*Math.PI, radius=.22+lift*.42;
                    client.level.addParticle(ParticleTypes.SOUL_FIRE_FLAME,
                            at.x+Math.cos(angle)*radius,at.y+.25+lift*2.1,at.z+Math.sin(angle)*radius,0,.032,0);
                }
            }
        }
    }

    private static boolean inScene(Minecraft client) {
        return client.level!=null && (state.phase().inAsh()?AshPlain.contains(client.level):
                Level.OVERWORLD.equals(client.level.dimension()));
    }

    static boolean guiding(Minecraft client) {
        return state.phase()==Phase.WALK && AshPlain.contains(client.level)
                && client.player!=null && client.player.isShiftKeyDown() && client.gui.screen()==null;
    }

    public static AftermathPolicy.Shot cameraShot(Minecraft client) {
        Vec3 at=bodyPosition();
        float partial=client.getDeltaTracker().getGameTimeDeltaPartialTick(false);
        return AftermathPolicy.camera(new AftermathPolicy.Point(at.x,at.y,at.z),sceneSeconds(partial));
    }
    public static void extractOverlay(GuiGraphicsExtractor g) {
        if(!active()) return;
        var client=Minecraft.getInstance();
        if(client.level==null || blackout==null && client.gui.screen()!=null && client.gui.screen().isPauseScreen()) return;
        int w=g.guiWidth(),h=g.guiHeight();
        g.nextStratum();
        g.pose().pushMatrix(); g.pose().identity();
        try {
            if(blackout!=null || !inScene(client)) {
                g.fill(0,0,w,h,0xFF000000);
                if(blackout!=null) blackout.draw(g);
                return;
            }
            float partial=client.getDeltaTracker().getGameTimeDeltaPartialTick(false);
            if(state.phase()==Phase.WALK) {
                double t=(localTicks+partial)/20.;
                if(depression()) {
                    var memory=AftermathPolicy.memory(state.token(),t);
                    line(g,"abjection.afterlife.thought."+memory.index(),h-h/6,memory.opacity(),0xD7DBE1);
                }
                timer(g);
                veil(g,1-AftermathPolicy.smooth(t/.95),0x100e0e);
                return;
            }
            double t=sceneSeconds(partial);
            int bar=Math.max(7,h/12);
            if(state.phase()==Phase.DEPARTURE) {
                g.fill(0,0,w,bar,0xff0c0b0c);
                g.fill(0,h-bar,w,h,0xff0c0b0c);
                if(t<.8) LifeHearts.heart(g,w*.5f-6,h-bar/2f-6,12,true,1,false);
                else if(t<3.1) LifeHearts.broken(g,w*.5f-6,h-bar/2f-6,12,true,t-.8);
                veil(g,1-AftermathPolicy.smooth(t/1.1),0);
                veil(g,AftermathPolicy.smooth((t-7.15)/1.25),0xdde9e8);
            } else {
                double end=AftermathPolicy.smooth((5.6-t)/1.1);
                int edge=(int)Math.round(bar*end);
                g.fill(0,0,w,edge,0xff0c0b0c);
                g.fill(0,h-edge,w,h,0xff0c0b0c);
                veil(g,1-AftermathPolicy.smooth(t/1.35),0xdde9e8);
                line(g,"abjection.afterlife.final",h*3/4,AftermathPolicy.smooth((t-.55)/.9)*end,0xF2F4EF);
            }
        } finally { g.pose().popMatrix(); }
    }

    private static void timer(GuiGraphicsExtractor g) {
        var font=Minecraft.getInstance().font;
        Component text=Component.literal(AftermathPolicy.timerText(remainingSeconds())).withStyle(TIMER_FONT);
        int x=g.guiWidth()-12-font.width(text),y=12;
        int color=remainingSeconds()<=10?0xFFFFCD99:0xFFEFE5D7;
        g.fill(x-17,y-5,g.guiWidth()-6,y+13,0xA01B1818);
        g.fill(x-17,y+12,g.guiWidth()-6,y+13,0x887A6E64);
        var client=Minecraft.getInstance();
        if(guiding(client)) {
            // Also works with particles disabled and when facing away from the arch.
            var path=AshPlain.toArch(client.player.position());
            int blue=0xFF98F5FD;
            g.pose().pushMatrix();
            g.pose().translate(x-8.5f,y+3.5f);
            if(path.arrived()) {
                g.pose().rotate((float)Math.PI/4);
                g.fill(-3,-3,3,3,blue);
                g.fill(-1,-1,1,1,0xFF295563);
            } else {
                g.pose().rotate(path.relativeAngle(client.player.getYRot()));
                g.fill(-1,-4,1,4,blue);
                g.fill(-2,-3,2,-1,blue);
                g.fill(-3,-2,3,0,blue);
                g.fill(-4,-1,4,1,blue);
            }
            g.pose().popMatrix();
        } else {
            for (int i=0;i<7;i++) {
                int r=Math.abs(3-i);
                g.fill(x-9-r,y+i,x-8+r,y+i+1,color);
            }
            g.fill(x-10,y+1,x-7,y+2,0xff57473c);
        }
        g.text(font,text,x,y,color,false);
    }
    private static void line(GuiGraphicsExtractor g,String key,int y,double amount,int color) {
        if(amount<.025) return;
        var font=Minecraft.getInstance().font;
        var lines=font.split(Component.translatable(key).withStyle(Style.EMPTY.withItalic(true)),
                Math.max(80,Math.min(340,g.guiWidth()-40)));
        int top=y-lines.size()*6;
        for(int i=0;i<lines.size();i++) {
            var text=lines.get(i);
            int x=(g.guiWidth()-font.width(text))/2;
            g.fill(x-5,top+i*12-2,g.guiWidth()-x+5,top+i*12+10,alpha(amount*.54,0x0b1012));
            g.text(font,text,x,top+i*12,alpha(amount,color),true);
        }
    }
    private static void veil(GuiGraphicsExtractor g,double strength,int tint) {
        if(strength>.004) g.fill(0,0,g.guiWidth(),g.guiHeight(),alpha(strength,tint));
    }
    private static int alpha(double amount,int rgb) {
        return ((int)Math.round(Math.clamp(amount,0,1)*255)<<24)|rgb;
    }
    private static void restoreCamera(Minecraft client) {
        if(previousCamera!=null) {
            client.options.setCameraType(previousCamera);
            if(client.player!=null) client.setCameraEntity(client.player);
            previousCamera=null;
        }
    }
    private static void stopMusic() {
        if(music!=null) music.close();
        music=null;
    }
    private static void stopBlackout() {
        if(blackout!=null) blackout.close();
        blackout=null;
    }
    private static void reset(Minecraft client) {
        stopBlackout();
        stopMusic();
        restoreCamera(client);
        state=AftermathPayload.NONE;
        localTicks=sinceSync=0;
    }
}
