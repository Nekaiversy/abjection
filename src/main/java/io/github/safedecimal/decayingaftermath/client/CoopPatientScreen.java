package io.github.safedecimal.decayingaftermath.client;

import com.mojang.blaze3d.platform.InputConstants;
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
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.PlayerSkin;
import net.minecraft.world.item.ItemStack;
import org.lwjgl.sdl.SDLMouse;

/** The regular anatomical inventory presentation, with the patient's body and helper's supplies. */
public final class CoopPatientScreen extends Screen {
    private static CoopCareNetwork.State state;
    private static int staleTicks;
    private final ProcedureCursor cursor=new ProcedureCursor();
    private PatientField field;
    private float scale;
    private int ox,oy,sourceSlot=-1;
    private boolean carrying,draggedSupply;
    private double pressX,pressY;
    private BodyPart selected=BodyPart.TORSO;
    public CoopPatientScreen(){super(Component.translatable("abjection.coop.care_title",state==null?"":state.name()));}
    public static void register() {
        net.minecraft.core.Registry.register(net.minecraft.client.core.registries.BuiltInClientRegistries.MENU_SCREEN,
                net.minecraft.core.registries.BuiltInRegistries.MENU.getKey(CoopInventoryMenu.TYPE),
                (net.minecraft.client.gui.screens.MenuScreens.ScreenConstructor<CoopInventoryMenu,CoopPatientInventoryScreen>)CoopPatientInventoryScreen::new);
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
    public static java.util.UUID patientUuid(){var patient=patient();return patient==null?null:patient.getUUID();}
    public static boolean isCareScreen(Screen screen) {
        return screen instanceof CoopPatientScreen||screen instanceof CoopPatientInventoryScreen
                ||screen instanceof MedicalProcedureScreen procedure&&procedure.isCareProcedure()
                ||screen instanceof DefibScreen defib&&defib.isCareProcedure()
                ||screen instanceof DislocationProcedureScreen reduction&&reduction.isCareProcedure();
    }
    public static void action(int action,int slot,BodyPart part,TreatmentKind treatment,float amount) {
        if(state!=null&&ClientPlayNetworking.canSend(CoopCareNetwork.Action.TYPE))ClientPlayNetworking.send(
                new CoopCareNetwork.Action(state.session(),new MedicalActionPayload(action,slot,part.ordinal(),treatment.ordinal(),amount)));
    }
    public static void control(int control) {
        if(state!=null&&ClientPlayNetworking.canSend(CoopCareNetwork.Control.TYPE))
            ClientPlayNetworking.send(new CoopCareNetwork.Control(state.session(),control));
    }
    static AbstractClientPlayer patient() {
        var client=Minecraft.getInstance();
        return state!=null&&client.level!=null&&client.level.getEntity(state.entityId()) instanceof AbstractClientPlayer p?p:null;
    }
    public static PlayerSkin patientSkin(){var patient=patient();return patient==null?null:patient.getSkin();}
    public static String patientName(){return state==null?"":state.name();}
    @Override protected void init() {
        field=BackpackClient.oldInventory()?null:new PatientField(width,height);
        if(field!=null) {
            scale=field.view.scale();ox=field.view.left();oy=field.view.top();
            return;
        }
        var view=CoopPatientLayout.forScreen(width,height);
        scale=view.scale();ox=view.x();oy=view.y();
    }
    @Override public boolean isPauseScreen(){return false;}
    @Override public boolean mouseScrolled(double x,double y,double horizontal,double vertical) {
        boolean shift=InputConstants.isKeyDown(InputConstants.KEY_LSHIFT)||InputConstants.isKeyDown(InputConstants.KEY_RSHIFT);
        return HandAxisRotation.shared().scroll(vertical,shift)||super.mouseScrolled(x,y,horizontal,vertical);
    }
    @Override public void tick() {
        if(!active()||minecraft.player==null||!minecraft.player.isAlive())minecraft.gui.setScreen(null);
    }
    private double localX(double x){return (x-ox)/scale;}
    private double localY(double y){return (y-oy)/scale;}
    @Override public void extractBackground(GuiGraphicsExtractor g) {
        if(field!=null)FieldArt.backdrop(g,width,height);
        else extractTransparentBackground(g);
    }
    private void extractField(GuiGraphicsExtractor g,double x,double y,BodySnapshot body) {
        var menu=minecraft.player.inventoryMenu;
        int hover=supplyAt(x,y);
        field.begin(g,x,y,selected,!carrying,false);
        PatientField.button(g,PatientField.INVENTORY,"abjection.coop.inventory",allowed(CoopPermission.INVENTORY_VIEW),x,y);
        PatientField.button(g,PatientField.CPR,"abjection.coop.cpr",allowed(CoopPermission.CPR)&&body.cardiacArrest(),x,y);
        PatientField.button(g,PatientField.TOURNIQUET,"abjection.coop.remove_tourniquet",
                allowed(CoopPermission.REMOVE_TOURNIQUET)&&body.part(selected).tourniquet(),x,y);
        PatientField.button(g,PatientField.SPLINT,"abjection.coop.remove_splint",
                allowed(CoopPermission.REMOVE_SPLINT)&&body.part(selected).splinted(),x,y);
        PatientField.button(g,PatientField.APPLY,"abjection.coop.apply",canUseSelected(),x,y);
        if(sourceSlot>=0) FieldAnatomy.fit(g,font,menu.getSlot(sourceSlot).getItem().getHoverName().getString(),
                420,129,165,FieldArt.TEXT);
        for(int id=9;id<36;id++) {
            if(!menu.getSlot(id).isActive())continue;
            var slot=PatientField.supply(id);
            FieldArt.tile(g,slot.x()-1,slot.y()-1,18,id==hover||id==sourceSlot?1:0);
            if(carrying&&sourceSlot==id)continue;
            var item=menu.getSlot(id).getItem();
            g.item(item,slot.x(),slot.y());g.itemDecorations(font,item,slot.x(),slot.y());
            MedicalSupplyOverlay.extract(g,item,slot.x(),slot.y());
        }
        Hotbar3dRenderer.draw(g,FieldLayout.CENTER,FieldLayout.HOTBAR,FieldLayout.STEP,hover,carrying?sourceSlot:-1);
        g.pose().popMatrix();
        int mx=g.mouseX(),my=g.mouseY();
        if(carrying&&sourceSlot>=0)g.item(menu.getSlot(sourceSlot).getItem(),mx-8,my-8);
        else if(hover>=0&&menu.getSlot(hover).hasItem())g.setTooltipForNextFrame(font,menu.getSlot(hover).getItem(),mx,my);
        MedicalPanelRenderer.extractTooltip(g,field.view.monitor(),mx,my);
    }
    @Override public void extractRenderState(GuiGraphicsExtractor g) {
        int mx=g.mouseX(), my=g.mouseY(); float partial=g.partialTicks();
        if(state==null||minecraft.player==null)return;
        double x=localX(mx),y=localY(my);BodySnapshot body=state.body();
        if(field!=null) {
            if(sourceSlot>=0&&(!minecraft.player.inventoryMenu.getSlot(sourceSlot).isActive()
                    ||!minecraft.player.inventoryMenu.getSlot(sourceSlot).hasItem())){sourceSlot=-1;carrying=false;}
            extractField(g,x,y,body);return;
        }
        extractPatientMonitor(g,CoopPatientLayout.forScreen(width,height));
        g.pose().pushMatrix();g.pose().translate(ox,oy);g.pose().scale(scale,scale);
        MedicalInventoryAppearance.body(g,font,body,patientSkin(),selected,x,y);
        for(int slot=9;slot<45;slot++) {
            var pos=MedicalInventoryLayout.slot(slot);
            if(slot<36)MedicalInventoryAppearance.slot(g,pos.x(),pos.y());
        }
        MedicalInventoryAppearance.hotbar(g);
        for(int slot=9;slot<45;slot++) {
            var pos=MedicalInventoryLayout.slot(slot);
            if(sourceSlot==slot)g.outline(pos.x()-1,pos.y()-1,18,18,0xFFFFFFFF);
            ItemStack stack=minecraft.player.inventoryMenu.getSlot(slot).getItem();
            if(carrying&&sourceSlot==slot)continue;
            g.item(stack,pos.x(),pos.y());g.itemDecorations(font,stack,pos.x(),pos.y());
            MedicalSupplyOverlay.extract(g,stack,pos.x(),pos.y());
        }
        g.text(font,Component.translatable("abjection.coop.your_supplies"),30,153,0xFFE3E3E3,false);
        g.fill(266,0,450,249,0xFF090909);g.outline(266,0,184,249,0xFF626262);
        FieldIcons.head(g,274,5,20,patientSkin());
        var titleLines=font.split(Component.translatable("abjection.coop.patient_inventory",state.name()),144);
        for(int i=0;i<Math.min(2,titleLines.size());i++)g.text(font,titleLines.get(i),298,7+i*10,0xFFF0F0F0,false);
        g.text(font,Component.translatable(selected.translationKey()),274,30,0xFFD6D6D6,false);
        drawButton(g,x,y,40,"abjection.coop.inventory",allowed(CoopPermission.INVENTORY_VIEW));
        drawButton(g,x,y,68,"abjection.coop.cpr",allowed(CoopPermission.CPR)&&body.cardiacTicks()<0);
        drawButton(g,x,y,96,"abjection.coop.remove_tourniquet",allowed(CoopPermission.REMOVE_TOURNIQUET)&&body.part(selected).tourniquet());
        drawButton(g,x,y,124,"abjection.coop.remove_splint",allowed(CoopPermission.REMOVE_SPLINT)&&body.part(selected).splinted());
        drawButton(g,x,y,164,"abjection.coop.apply",canUseSelected());
        drawButton(g,x,y,223,"gui.done",true);
        if(sourceSlot>=0) {
            var item=minecraft.player.inventoryMenu.getSlot(sourceSlot).getItem();
            var lines=font.split(item.getHoverName(),164);
            for(int i=0;i<Math.min(3,lines.size());i++)g.text(font,lines.get(i),274,192+i*10,0xFFBCBCBC,false);
        }
        g.pose().popMatrix();
        int hovered=supplyAt(x,y);
        if(hovered>=0&&!carrying)g.setTooltipForNextFrame(font,minecraft.player.inventoryMenu.getSlot(hovered).getItem(),mx,my);
        else extractPatientTooltip(g,body,selected,x,y,mx,my,width);
        MedicalPanelRenderer.extractTooltip(g,CoopPatientLayout.forScreen(width,height).panel(),mx,my);
        if(carrying&&sourceSlot>=0)g.item(minecraft.player.inventoryMenu.getSlot(sourceSlot).getItem(),mx-8,my-8);
        extractHand(g,mx,my,carrying);
    }
    static void extractPatientMonitor(GuiGraphicsExtractor g,CoopPatientLayout.View view) {
        MedicalPanelRenderer.extract(g,view.panel());
    }
    static void extractPatientTooltip(GuiGraphicsExtractor g,BodySnapshot body,BodyPart selected,double x,double y,int mx,int my,int width) {
        var client=Minecraft.getInstance();var font=client.font;
        var inspected=MedicalOrganOverlay.inspectedPart(body,x,y,selected,MedicalInventoryAppearance.slim(patientSkin()));
        var organ=MedicalOrganOverlay.hover(body,x,y,inspected);
        BodyPart part=organ==null?MinecraftBodyLayout.partAt(x,y,MedicalInventoryAppearance.slim(patientSkin()),p->body.part(p).amputated()):organ.part();
        var details=part==null ? PartCallouts.tooltip(body,x,y) : MedicalInventoryScreen.inspectionTooltip(body,part,organ);
        if(details.isEmpty())return;
        var view=CoopPatientLayout.forScreen(width,g.guiHeight());
        OrganCallouts.tooltip(g,font,body,details,mx,my,width,view.y(),view.scale());
    }
    private void extractHand(GuiGraphicsExtractor g,int mx,int my,boolean holding) {
        if(minecraft.gui.screen()==this&&minecraft.isWindowActive()) {
            g.nextStratum();extractCursorHand(g,mx,my,width,height,holding);cursor.hide(minecraft.getWindow().handle());
        }else cursor.restore();
    }
    static void extractCursorHand(GuiGraphicsExtractor g,int mx,int my,int width,int height,boolean holding) {
        g.pose().pushMatrix();g.pose().translate(mx,my);g.pose().scale(.28f,.28f);
        CuMedicalHand.extract(g,0,0,HandPositionPose.at(mx,my,width,height,false),HandAxisRotation.shared().angle(),holding);
        g.pose().popMatrix();
    }
    private void drawButton(GuiGraphicsExtractor g,double mx,double my,int y,String key,boolean enabled) {
        int x=CoopPatientLayout.SIDE_X,w=CoopPatientLayout.SIDE_WIDTH;
        boolean hover=inside(mx,my,x,y,w,22);
        g.fill(x,y,x+w,y+22,!enabled?0xFF111111:hover?0xFF383838:0xFF202020);
        g.outline(x,y,w,22,enabled?(hover?0xFFE4E4E4:0xFF777777):0xFF353535);
        String text=font.plainSubstrByWidth(Component.translatable(key).getString(),w-8);
        g.centeredText(font,text,x+w/2,y+7,enabled?0xFFE7E7E7:0xFF646464);
    }
    private static boolean inside(double x,double y,int bx,int by,int w,int h){return x>=bx&&x<bx+w&&y>=by&&y<by+h;}
    private int supplyAt(double x,double y) {
        if(field!=null)return PatientField.supplyAt(x,y);
        for(int slot=9;slot<45;slot++) {
            var pos=MedicalInventoryLayout.slot(slot);
            if(inside(x,y,pos.x()-1,pos.y()-1,18,18))return slot;
        }
        return -1;
    }
    private boolean canUseSelected() {
        if(minecraft.player==null||sourceSlot<0||!minecraft.player.inventoryMenu.getSlot(sourceSlot).isActive())return false;
        ItemStack item=minecraft.player.inventoryMenu.getSlot(sourceSlot).getItem();
        if(item.getItem() instanceof DefibrillatorItem d)return selected==BodyPart.TORSO&&allowed(d.automatic()?CoopPermission.AED:CoopPermission.MANUAL_DEFIB);
        TreatmentKind kind=MedicalItems.isAmputationTool(item)?TreatmentKind.AMPUTATION:MedicalItems.treatment(item);
        return kind!=null&&allowed(CoopPermission.forTreatment(kind))&&(!kind.requiresLimb()||selected.isLimb())
                &&(!kind.requiresTorso()||selected==BodyPart.TORSO)&&(kind!=TreatmentKind.LOBOTOMY||selected==BodyPart.HEAD)
                &&(kind!=TreatmentKind.AMPUTATION||!snapshot().part(selected).amputated());
    }
    private void applySelected() {
        if(!canUseSelected())return;
        carrying=false;
        ItemStack item=minecraft.player.inventoryMenu.getSlot(sourceSlot).getItem();
        if(item.getItem() instanceof DefibrillatorItem) {
            if(ClientPlayNetworking.canSend(CoopCareNetwork.Defib.TYPE))ClientPlayNetworking.send(new CoopCareNetwork.Defib(session(),sourceSlot));
            return;
        }
        TreatmentKind kind=MedicalItems.isAmputationTool(item)?TreatmentKind.AMPUTATION:MedicalItems.treatment(item);
        minecraft.gui.setScreen(new MedicalProcedureScreen(this,sourceSlot,selected,kind));
    }
    private BodyPart patientPart(double x,double y) {
        return field!=null?field.pointed(x,y):MinecraftBodyLayout.partAt(x,y,MedicalInventoryAppearance.slim(patientSkin()),p->snapshot().part(p).amputated());
    }
    private boolean clickedControl(double x,double y,int legacyY,MinecraftBodyLayout.Box button) {
        return field!=null?button.contains(x,y):inside(x,y,CoopPatientLayout.SIDE_X,legacyY,CoopPatientLayout.SIDE_WIDTH,22);
    }
    @Override public boolean mouseClicked(MouseButtonEvent event,boolean doubleClick) {
        if(event.button()!=SDLMouse.SDL_BUTTON_LEFT||state==null)return super.mouseClicked(event,doubleClick);
        double x=localX(event.x()),y=localY(event.y());
        int supply=supplyAt(x,y);
        if(supply>=0){sourceSlot=supply;carrying=!minecraft.player.inventoryMenu.getSlot(supply).getItem().isEmpty();draggedSupply=false;pressX=x;pressY=y;return true;}
        if(field!=null&&FieldLayout.TURN.contains(x,y)){field.rotate();return true;}
        BodyPart part=patientPart(x,y);
        if(part!=null){
            selected=part;
            if(carrying)applySelected();
            else if(snapshot().part(part).dislocated()&&allowed(CoopPermission.REDUCE_DISLOCATION))
                minecraft.gui.setScreen(new DislocationProcedureScreen(this,part));
            return true;
        }
        if(clickedControl(x,y,40,PatientField.INVENTORY)&&allowed(CoopPermission.INVENTORY_VIEW)){carrying=false;control(CoopCareNetwork.INVENTORY);return true;}
        if(clickedControl(x,y,68,PatientField.CPR)&&allowed(CoopPermission.CPR)&&snapshot().cardiacArrest()){control(CoopCareNetwork.CPR);return true;}
        if(clickedControl(x,y,96,PatientField.TOURNIQUET)&&allowed(CoopPermission.REMOVE_TOURNIQUET)&&snapshot().part(selected).tourniquet()) {action(MedicalActionPayload.REMOVE_TOURNIQUET,0,selected,TreatmentKind.TOURNIQUET,0);return true;}
        if(clickedControl(x,y,124,PatientField.SPLINT)&&allowed(CoopPermission.REMOVE_SPLINT)&&snapshot().part(selected).splinted()) {action(MedicalActionPayload.REMOVE_SPLINT,0,selected,TreatmentKind.SPLINT,0);return true;}
        if(clickedControl(x,y,164,PatientField.APPLY)){applySelected();return true;}
        if(clickedControl(x,y,223,PatientField.CLOSE)){onClose();return true;}
        carrying=false;return super.mouseClicked(event,doubleClick);
    }
    @Override public boolean mouseDragged(MouseButtonEvent event,double dx,double dy) {
        if(carrying){draggedSupply|=Math.hypot(localX(event.x())-pressX,localY(event.y())-pressY)>3;return true;}
        return super.mouseDragged(event,dx,dy);
    }
    @Override public boolean mouseReleased(MouseButtonEvent event) {
        if(carrying&&draggedSupply&&event.button()==SDLMouse.SDL_BUTTON_LEFT) {
            draggedSupply=false;
            var part=patientPart(localX(event.x()),localY(event.y()));
            if(part!=null){selected=part;applySelected();}return true;
        }
        return super.mouseReleased(event);
    }
    @Override public void removed(){cursor.restore();super.removed();}
    @Override public void onClose() {control(CoopCareNetwork.CLOSE);reset();minecraft.gui.setScreen(null);}
}
