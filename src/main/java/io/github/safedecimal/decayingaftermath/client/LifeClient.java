package io.github.safedecimal.decayingaftermath.client;

import io.github.safedecimal.decayingaftermath.network.LifeStatePayload;
import io.github.safedecimal.decayingaftermath.network.LifeChoicePayload;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.network.chat.Component;

public final class LifeClient {
    private static LifeStatePayload state;
    private static long animationStart;
    private static int animation, previous, previousCapacity;
    private LifeClient() {}
    public static void register() {
        ClientPlayNetworking.registerGlobalReceiver(LifeStatePayload.TYPE,(p,c)->c.client().execute(()->receive(p)));
        ClientPlayConnectionEvents.DISCONNECT.register((h,c)->{state=null;animation=0;animationStart=0;});
        ClientTickEvents.END_CLIENT_TICK.register(c->{
            if(state!=null&&state.enabled()&&state.remaining()==0&&c.gui.screen() instanceof DeathScreen)c.gui.setScreen(null);
        });
    }
    private static void receive(LifeStatePayload p) {
        if(p.remaining()<0||p.capacity()<1||p.capacity()>100||p.remaining()>p.capacity())return;
        var client=Minecraft.getInstance();
        if(p.event()==LifeStatePayload.SETUP){client.gui.setScreen(new LifeModeScreen(p.dedicated(),p.revision()));return;}
        if(state!=null && p.event()!=LifeStatePayload.SNAPSHOT && p.revision()<=state.revision())return;
        LifeSound cue = LifeSound.cue(state, p);
        if(cue != null) cue.play();
        if(p.event()==LifeStatePayload.ENABLED || p.event()==LifeStatePayload.LOST || p.event()==LifeStatePayload.REFUSED) {
            previous=state==null?p.remaining()+1:state.remaining();
            previousCapacity=state==null?p.capacity():state.capacity();
            animation=p.event();animationStart=System.nanoTime();
        }
        state=p;
        if(!p.enabled())animation=0;
        if(p.event()==LifeStatePayload.CHANGED){animation=0;animationStart=0;}
        if(p.event()==LifeStatePayload.ENABLED && client.gui.screen() instanceof LifeModeScreen)client.gui.setScreen(null);
    }
    static void choose(int count,long revision) {ClientPlayNetworking.send(new LifeChoicePayload(count,revision));}
    static int[] corner(int width,int height) {
        int hudWidth=state==null?110:state.capacity()>10?55:state.capacity()*11;
        return XaeroLifeHud.corner(width,height,hudWidth);
    }
    static boolean finishedSpectatorNotice(boolean banOnZero, int animation, double seconds) {
        return !banOnZero && (animation != 3 || seconds >= 7.5);
    }
    public static void extract(GuiGraphicsExtractor g) {
        if(state==null||!state.enabled()||Minecraft.getInstance().player==null)return;
        double t=(System.nanoTime()-animationStart)/1e9;
        if(animation==3&&state.remaining()>0&&t>4.2)animation=0;
        if(animation==2&&t>1.3)animation=0;
        boolean zero=state.remaining()==0;
        if (zero && finishedSpectatorNotice(state.banOnZero(),animation,t)) {
            animation=0;
            return;
        }
        if(Minecraft.getInstance().gui.hud.isHidden()&&animation==0&&!zero)return;
        int[] corner=corner(g.guiWidth(),g.guiHeight());
        if(animation==5){
            double outward=LifeHearts.ease((t-3.4)/.9);
            float size=(float)(27-17*outward);
            float x=(float)((g.guiWidth()/2d-13.5)*(1-outward)+corner[0]*outward);
            float y=(float)((g.guiHeight()/2d-13.5)*(1-outward)+corner[1]*outward);
            LifeHearts.refused(g,x,y,size,t);
            if(t>=.75&&t<3.8)g.centeredText(Minecraft.getInstance().font,Component.translatable("abjection.lives.refused").getString(),g.guiWidth()/2,
                    Math.min(g.guiHeight()-30,g.guiHeight()/2+37),0xFFFFFFFF);
            if(t>4.3)animation=0;
            return;
        }
        if(animation==0&&!zero){hud(g,corner[0],corner[1],state.remaining(),state.capacity());return;}
        if(animation==2) {
            double mix=LifeHearts.ease((t-.25)/.95);
            int count=state.capacity();
            if(count>10) {
                int columns=10,rows=(count+9)/10;
                float cell=Math.min(24,Math.min((g.guiWidth()-24f)/columns,(g.guiHeight()-56f)/rows));
                for(int i=0;i<count;i++) {
                    float fromX=g.guiWidth()/2f-columns*cell/2+(i%columns)*cell;
                    float fromY=g.guiHeight()/2f-rows*cell/2+(i/columns)*cell;
                    LifeHearts.heart(g,(float)(fromX+(corner[0]-fromX)*mix),(float)(fromY+(corner[1]-fromY)*mix),
                            (float)(cell-4+(11-cell+4)*mix),i<state.remaining(),(float)(1-mix),false);
                }
                g.pose().pushMatrix();g.pose().translate((float)(g.guiWidth()/2d-25+(corner[0]-g.guiWidth()/2d+25)*mix),
                        (float)(g.guiHeight()/2d+(corner[1]-g.guiHeight()/2d)*mix));
                LifeHearts.counter(g,0,0,state.remaining(),(float)mix);g.pose().popMatrix();
            } else for(int i=0;i<count;i++) {
                float x=(float)(g.guiWidth()/2d-count*10+i*20+(corner[0]+i*11-g.guiWidth()/2d+count*10-i*20)*mix);
                float y=(float)(g.guiHeight()/2d+(corner[1]-g.guiHeight()/2d)*mix);
                LifeHearts.heart(g,x,y,(float)(18-8*mix),i<state.remaining(),1,false);
            }
            return;
        }
        if(zero&&animation!=3) {terminal(g);return;}
        int capacity=Math.max(previousCapacity,state.capacity());
        double inward=LifeHearts.ease(t/.75),outward=zero?0:LifeHearts.ease((t-3.3)/.9);
        double centered=inward*(1-outward);
        if(capacity>10 && centered<.01){hud(g,corner[0],corner[1],t<1?previous:state.remaining(),state.capacity());return;}
        int cols=Math.min(capacity,10),rows=(capacity+cols-1)/cols;
        float cell=Math.min(24,Math.min((g.guiWidth()-24f)/cols,(g.guiHeight()-56f)/rows));
        float size=(float)(10+(cell-14)*centered);
        if(capacity>10) {
            double gridAlpha=LifeHearts.ease((t-.45)/.3)*(1-outward);
            if(gridAlpha<1) {
                float x=(float)(corner[0]+(g.guiWidth()/2d-25-corner[0])*centered);
                float y=(float)(corner[1]+(g.guiHeight()/2d-corner[1])*centered);
                LifeHearts.counter(g,x,y,t<1?previous:state.remaining(),(float)(1-gridAlpha));
            }
            for(int i=0;i<capacity;i++) {
                float x=g.guiWidth()/2f-cols*cell/2+(i%cols)*cell;
                float y=g.guiHeight()/2f-rows*cell/2+(i/cols)*cell;
                boolean breaking=zero||i>=state.remaining()&&i<previous;
                if(breaking&&t>=1)LifeHearts.broken(g,x,y,cell-4,!zero,t-1);
                else LifeHearts.heart(g,x,y,cell-4,!zero&&i<state.remaining(),(float)gridAlpha,false);
            }
            if(zero&&t>=3.3)terminal(g);
            return;
        }
        for(int i=0;i<capacity;i++) {
            double cx=g.guiWidth()/2d-cols*cell/2+(i%cols)*cell;
            double cy=g.guiHeight()/2d-rows*cell/2+(i/cols)*cell;
            float x=(float)((corner[0]+i*11)*(1-centered)+cx*centered);
            float y=(float)(corner[1]*(1-centered)+cy*centered);
            boolean breaking=zero||i>=state.remaining()&&i<previous;
            boolean full=!zero&&(i<(t<1?previous:state.remaining())||breaking);
            if(breaking&&t>=1)LifeHearts.broken(g,x,y,size,full,t-1);
            else LifeHearts.heart(g,x,y,size,full,1,false);
        }
        if(zero&&t>=3.3)terminal(g);
    }
    private static void hud(GuiGraphicsExtractor g,int x,int y,int remaining,int capacity) {
        if(capacity>10){
            LifeHearts.counter(g,x,y,remaining);
            if(BerserkClient.active())LifeHearts.golden(g,x,y,11);
            return;
        }
        for(int i=0;i<capacity;i++){
            if(i==0&&remaining>0&&BerserkClient.active())LifeHearts.golden(g,x,y,10);
            else LifeHearts.heart(g,x+i*11,y,10,i<remaining,1,false);
        }
    }
    private static void terminal(GuiGraphicsExtractor g) {
        var client=Minecraft.getInstance();String text=Component.translatable(state.banOnZero()?"abjection.lives.banned":"abjection.lives.spectator").getString();
        float scale=Math.min(2.2f,(g.guiWidth()-20f)/Math.max(1,client.font.width(text)));
        g.pose().pushMatrix();g.pose().translate(g.guiWidth()/2f,g.guiHeight()/2f);g.pose().scale(scale,scale);
        g.centeredText(client.font,text,0,-4,0xFFAA0000);g.pose().popMatrix();
    }
}
