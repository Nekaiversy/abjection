package io.github.safedecimal.decayingaftermath.client;

import io.github.safedecimal.decayingaftermath.coop.CoopPermission;
import io.github.safedecimal.decayingaftermath.medical.*;
import io.github.safedecimal.decayingaftermath.network.*;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.PlayerModelType;
import net.minecraft.world.entity.player.PlayerSkin;
import net.minecraft.world.item.ItemStack;
import org.lwjgl.sdl.SDLMouse;

/** Patient anatomy and the helper's supplies. Medical inputs reuse the complete existing minigames. */
public final class CoopPatientScreen extends Screen {
    private static final int CANVAS_W=480,CANVAS_H=282;
    private static CoopCareNetwork.State state;
    private static int staleTicks;
    private float scale;
    private int ox,oy,sourceSlot=-1;
    private BodyPart selected=BodyPart.TORSO;
    public CoopPatientScreen(){super(Component.translatable("abjection.coop.care_title",state==null?"":state.name()));}
    public static void register() {
        net.minecraft.client.gui.screens.MenuScreens.register(CoopInventoryMenu.TYPE,CoopPatientInventoryScreen::new);
        ClientPlayNetworking.registerGlobalReceiver(CoopCareNetwork.State.TYPE,(p,c)->c.client().execute(()->{
            if(!p.open()&&(state==null||state.session()!=p.session()))return;
            state=p;staleTicks=0;
            if(p.open()) {CoopInteractionClient.clearFeedback();c.client().gui.setScreen(new CoopPatientScreen());}
        }));
        ClientPlayNetworking.registerGlobalReceiver(CoopCareNetwork.Closed.TYPE,(p,c)->c.client().execute(()->{
            if(state==null||state.session()!=p.session())return;
            state=null;
            if(isCareScreen(c.client().gui.screen()))c.client().gui.setScreen(null);
        }));
        ClientPlayConnectionEvents.DISCONNECT.register((h,c)->reset());
        ClientTickEvents.END_CLIENT_TICK.register(c->{
            if(state!=null&&++staleTicks>80) {
                state=null;if(isCareScreen(c.gui.screen()))c.gui.setScreen(null);
            }
        });
    }
    public static void reset(){state=null;staleTicks=0;}
    public static boolean active(){return state!=null;}
    public static boolean allowed(CoopPermission permission){return state!=null&&(state.permissions()&permission.bit())!=0;}
    public static BodySnapshot snapshot(){return state==null?new BodyModel().snapshot():state.body();}
    public static int session(){return state==null?-1:state.session();}
    public static boolean isCareScreen(Screen screen) {
        return screen instanceof CoopPatientScreen||screen instanceof CoopPatientInventoryScreen
                ||screen instanceof MedicalProcedureScreen procedure&&procedure.isCareProcedure()
                ||screen instanceof DefibScreen defib&&defib.isCareProcedure();
    }
    public static void action(int action,int slot,BodyPart part,TreatmentKind treatment,float amount) {
        if(state!=null&&ClientPlayNetworking.canSend(CoopCareNetwork.Action.TYPE))ClientPlayNetworking.send(
                new CoopCareNetwork.Action(state.session(),new MedicalActionPayload(action,slot,part.ordinal(),treatment.ordinal(),amount)));
    }
    public static void control(int control) {
        if(state!=null&&ClientPlayNetworking.canSend(CoopCareNetwork.Control.TYPE))
            ClientPlayNetworking.send(new CoopCareNetwork.Control(state.session(),control));
    }
    @Override protected void init() {
        scale=Math.max(.35f,Math.min(1.5f,Math.min((width-12f)/CANVAS_W,(height-12f)/CANVAS_H)));
        ox=Math.round((width-CANVAS_W*scale)/2);oy=Math.round((height-CANVAS_H*scale)/2);
    }
    @Override public boolean isPauseScreen(){return false;}
    @Override public void tick() {
        if(!active()||minecraft.player==null||!minecraft.player.isAlive())minecraft.gui.setScreen(null);
    }
    private double localX(double x){return (x-ox)/scale;}
    private double localY(double y){return (y-oy)/scale;}
    private static AbstractClientPlayer patient() {
        var client=Minecraft.getInstance();
        return state!=null&&client.level!=null&&client.level.getEntity(state.entityId()) instanceof AbstractClientPlayer p?p:null;
    }
    public static PlayerSkin patientSkin(){var patient=patient();return patient==null?null:patient.getSkin();}
    @Override public void extractBackground(GuiGraphicsExtractor g,int mx,int my,float partial) {extractTransparentBackground(g);}
    @Override public void extractRenderState(GuiGraphicsExtractor g,int mx,int my,float partial) {
        if(state==null||minecraft.player==null)return;
        double x=localX(mx),y=localY(my);BodySnapshot body=state.body();
        g.pose().pushMatrix();g.pose().translate(ox,oy);g.pose().scale(scale,scale);
        g.fill(0,0,CANVAS_W,CANVAS_H,0xF0181E20);g.outline(0,0,CANVAS_W,CANVAS_H,0xFF687879);
        g.text(font,Component.translatable("abjection.coop.patient_inventory",state.name()),10,10,0xFFE9F6F1,false);
        g.pose().pushMatrix();g.pose().translate(5,34);
        MedicalPanelRenderer.extractMonitor(g,body,state.name(),Math.round(body.bpm()));g.pose().popMatrix();
        var p=patient();boolean slim=p!=null&&p.getSkin().model()==PlayerModelType.SLIM;
        g.pose().pushMatrix();g.pose().translate(124,24);
        for(BodyPart part:BodyPart.values()) {
            var condition=body.part(part);var box=MinecraftBodyLayout.visibleBox(part,slim,condition.amputated());
            int channel=Math.round(130+125*condition.integrity());int tint=0xFFFF0000|channel<<8|channel;
            if(p!=null&&!condition.amputated())drawPatientPart(g,p,part,box,tint,slim);
            else g.fill(box.x(),box.y(),box.x()+box.width(),box.y()+box.height(),0xFF702F34);
            MinecraftBodyRenderer.outline(g,box,selected==part?0xFF7CEBD0:0xFF82908D);
            MedicalStatusIcons.body(g,condition,box);
        }
        BodyPart hover=MedicalOrganOverlay.inspectedPart(body,x-124,y-24,selected,slim);
        MedicalOrganOverlay.extract(g,body,x-124,y-24,hover,slim);
        g.pose().popMatrix();
        g.text(font,Component.translatable(selected.translationKey()),146,178,0xFFACE8CE,false);
        g.text(font,Component.translatable("abjection.coop.your_supplies"),152,191,0xFFC7D2CE,false);
        for(int i=0;i<36;i++) {
            int slot=i<27?9+i:36+i-27,sx=152+(i%9)*18,sy=204+(i/9)*18;
            g.fill(sx-1,sy-1,sx+17,sy+17,sourceSlot==slot?0xFF589C86:0xFF495653);
            g.fill(sx,sy,sx+16,sy+16,0xFF26332E);
            ItemStack stack=minecraft.player.inventoryMenu.getSlot(slot).getItem();
            g.item(stack,sx,sy);g.itemDecorations(font,stack,sx,sy);
            MedicalSupplyOverlay.extract(g,stack,sx,sy);
        }
        drawButton(g,x,y,338,40,"abjection.coop.inventory",allowed(CoopPermission.INVENTORY_VIEW));
        drawButton(g,x,y,338,68,"abjection.coop.cpr",allowed(CoopPermission.CPR)&&body.cardiacTicks()<0);
        drawButton(g,x,y,338,96,"abjection.coop.remove_tourniquet",allowed(CoopPermission.REMOVE_TOURNIQUET)&&body.part(selected).tourniquet());
        drawButton(g,x,y,338,124,"abjection.coop.remove_splint",allowed(CoopPermission.REMOVE_SPLINT)&&body.part(selected).splinted());
        drawButton(g,x,y,338,164,"abjection.coop.apply",canUseSelected());
        drawButton(g,x,y,338,244,"gui.done",true);
        if(sourceSlot>=0) {
            var item=minecraft.player.inventoryMenu.getSlot(sourceSlot).getItem();
            var lines=font.split(item.getHoverName(),126);
            for(int i=0;i<Math.min(3,lines.size());i++)g.text(font,lines.get(i),340,193+i*10,0xFFA9BBB3,false);
        }
        g.pose().popMatrix();
        int hovered=supplyAt(x,y);
        if(hovered>=0)g.setTooltipForNextFrame(font,minecraft.player.inventoryMenu.getSlot(hovered).getItem(),mx,my);
    }
    private static void drawPatientPart(GuiGraphicsExtractor g,AbstractClientPlayer p,BodyPart part,MinecraftBodyLayout.Box b,int tint,boolean slim) {
        var face=MinecraftBodyLayout.face(part,slim);var texture=p.getSkin().body().texturePath();
        int w=b.width(),h=b.height(),x=b.x(),y=b.y();boolean rotated=part==BodyPart.LEFT_ARM||part==BodyPart.RIGHT_ARM;
        if(rotated) {
            g.pose().pushMatrix();
            if(part==BodyPart.LEFT_ARM){g.pose().translate(x,y+h);g.pose().rotate((float)(-Math.PI/2));}
            else {g.pose().translate(x+w,y);g.pose().rotate((float)(Math.PI/2));}
            int old=w;w=h;h=old;x=y=0;
        }
        g.blit(RenderPipelines.GUI_TEXTURED,texture,x,y,(float)face.u(),(float)face.v(),w,h,face.width(),face.height(),64,64,tint);
        g.blit(RenderPipelines.GUI_TEXTURED,texture,x,y,(float)face.outerU(),(float)face.outerV(),w,h,face.width(),face.height(),64,64,tint);
        if(rotated)g.pose().popMatrix();
    }
    private void drawButton(GuiGraphicsExtractor g,double mx,double my,int x,int y,String key,boolean enabled) {
        boolean hover=inside(mx,my,x,y,136,22);
        g.fill(x,y,x+136,y+22,!enabled?0xFF252D2B:hover?0xFF48675C:0xFF344B42);
        g.outline(x,y,136,22,enabled?0xFF7EAA98:0xFF414C47);
        String text=font.plainSubstrByWidth(Component.translatable(key).getString(),128);
        g.centeredText(font,text,x+68,y+7,enabled?0xFFE7F1EB:0xFF67746E);
    }
    private static boolean inside(double x,double y,int bx,int by,int w,int h){return x>=bx&&x<bx+w&&y>=by&&y<by+h;}
    private static int supplyAt(double x,double y) {
        int col=(int)((x-152)/18),row=(int)((y-204)/18);
        if(!inside(x,y,152,204,162,72)||col<0||col>=9||row<0||row>=4)return -1;
        int i=row*9+col;return i<27?9+i:36+i-27;
    }
    private boolean canUseSelected() {
        if(minecraft.player==null||sourceSlot<0)return false;
        ItemStack item=minecraft.player.inventoryMenu.getSlot(sourceSlot).getItem();
        if(item.getItem() instanceof DefibrillatorItem d)return selected==BodyPart.TORSO&&allowed(d.automatic()?CoopPermission.AED:CoopPermission.MANUAL_DEFIB);
        TreatmentKind kind=MedicalItems.isAmputationTool(item)?TreatmentKind.AMPUTATION:MedicalItems.treatment(item);
        return kind!=null&&allowed(CoopPermission.forTreatment(kind))&&(!kind.requiresLimb()||selected.isLimb())
                &&(!kind.requiresTorso()||selected==BodyPart.TORSO)&&(kind!=TreatmentKind.LOBOTOMY||selected==BodyPart.HEAD)
                &&(kind!=TreatmentKind.AMPUTATION||!snapshot().part(selected).amputated());
    }
    private void applySelected() {
        if(!canUseSelected())return;
        ItemStack item=minecraft.player.inventoryMenu.getSlot(sourceSlot).getItem();
        if(item.getItem() instanceof DefibrillatorItem) {
            if(ClientPlayNetworking.canSend(CoopCareNetwork.Defib.TYPE))ClientPlayNetworking.send(new CoopCareNetwork.Defib(session(),sourceSlot));
            return;
        }
        TreatmentKind kind=MedicalItems.isAmputationTool(item)?TreatmentKind.AMPUTATION:MedicalItems.treatment(item);
        minecraft.gui.setScreen(new MedicalProcedureScreen(this,sourceSlot,selected,kind));
    }
    @Override public boolean mouseClicked(MouseButtonEvent event,boolean doubleClick) {
        if(event.button()!=SDLMouse.SDL_BUTTON_LEFT||state==null)return super.mouseClicked(event,doubleClick);
        double x=localX(event.x()),y=localY(event.y());
        int supply=supplyAt(x,y);if(supply>=0){sourceSlot=supply;return true;}
        var patient=patient();boolean slim=patient!=null&&patient.getSkin().model()==PlayerModelType.SLIM;
        BodyPart part=MinecraftBodyLayout.partAt(x-124,y-24,slim,p->snapshot().part(p).amputated());
        if(part!=null){selected=part;return true;}
        if(inside(x,y,338,40,136,22)){control(CoopCareNetwork.INVENTORY);return true;}
        if(inside(x,y,338,68,136,22)&&allowed(CoopPermission.CPR)){control(CoopCareNetwork.CPR);return true;}
        if(inside(x,y,338,96,136,22)&&allowed(CoopPermission.REMOVE_TOURNIQUET)) {action(MedicalActionPayload.REMOVE_TOURNIQUET,0,selected,TreatmentKind.TOURNIQUET,0);return true;}
        if(inside(x,y,338,124,136,22)&&allowed(CoopPermission.REMOVE_SPLINT)) {action(MedicalActionPayload.REMOVE_SPLINT,0,selected,TreatmentKind.SPLINT,0);return true;}
        if(inside(x,y,338,164,136,22)){applySelected();return true;}
        if(inside(x,y,338,244,136,22)){onClose();return true;}
        return super.mouseClicked(event,doubleClick);
    }
    @Override public void onClose() {control(CoopCareNetwork.CLOSE);reset();minecraft.gui.setScreen(null);}
}
