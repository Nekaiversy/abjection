package io.github.safedecimal.decayingaftermath.client;

import io.github.safedecimal.decayingaftermath.client.mixin.SlotPositionAccessor;
import io.github.safedecimal.decayingaftermath.medical.BodyPart;
import io.github.safedecimal.decayingaftermath.medical.CoopInventoryMenu;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.inventory.SlotWidget;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import org.lwjgl.sdl.SDLMouse;

/** The same anatomical inventory as self, backed by server-guarded patient slots. */
public final class CoopPatientInventoryScreen extends CanvasContainerScreen<CoopInventoryMenu> {
    private final ProcedureCursor cursor=new ProcedureCursor();
    private PatientField field;
    private MouseButtonEvent pointer;
    private float scale=1;
    private int originX,originY;
    private BodyPart selected=BodyPart.TORSO;
    public CoopPatientInventoryScreen(CoopInventoryMenu menu,Inventory inventory,Component title){
        super(menu,inventory,title,BackpackClient.oldInventory()?CoopPatientLayout.WIDTH:FieldLayout.WIDTH,
                BackpackClient.oldInventory()?CoopPatientLayout.HEIGHT:FieldLayout.HEIGHT);
    }
    @Override protected void init() {
        super.init();leftPos=topPos=0;
        field=BackpackClient.oldInventory()?null:new PatientField(width,height);
        if(field==null) {
            var view=CoopPatientLayout.forScreen(width,height);
            scale=view.scale();originX=view.x();originY=view.y();
        } else {
            scale=field.view.scale();originX=field.view.left();originY=field.view.top();
        }
        for(int index=0;index<menu.slots.size();index++) {
            var pos=field!=null?PatientField.menuSlot(index):index<CoopInventoryMenu.PATIENT_SLOTS?CoopPatientLayout.patientSlot(index):CoopPatientLayout.helperSlot(index);
            var slot=(SlotPositionAccessor)(Object)menu.slots.get(index);
            slot.decayingAftermath$setX(pos.x());slot.decayingAftermath$setY(pos.y());
        }
        updateSlotWidgets();
    }
    private double localX(double x){return (x-originX)/scale;}
    private double localY(double y){return (y-originY)/scale;}
    private MouseButtonEvent local(MouseButtonEvent e){return new MouseButtonEvent(localX(e.x()),localY(e.y()),e.buttonInfo());}
    // 26.4's vanilla getHoveredSlot re-reads the unscaled window cursor, even during
    // a button event. Resolve both keyboard and mouse operations in the painted canvas.
    @Override protected SlotWidget getHoveredSlot() {
        var window=minecraft.getWindow();
        double x=pointer!=null?pointer.x():localX(minecraft.mouseHandler.getScaledXPos(window));
        double y=pointer!=null?pointer.y():localY(minecraft.mouseHandler.getScaledYPos(window));
        for(Slot slot:menu.slots) {
            if(!slot.isActive()||hideSlot(slot))continue;
            if(inside(x,y,slot.x-1,slot.y-1,18,18))return widget(slot);
        }
        return null;
    }
    @Override protected boolean hideSlot(Slot s) {
        return field!=null && (s.index<27 && PatientField.patientLocked() || !s.isActive());
    }
    @Override public void extractBackground(GuiGraphicsExtractor g) {
        int mx=g.mouseX(), my=g.mouseY(); float partial=g.partialTicks();
        if(field!=null) {
            FieldArt.backdrop(g,width,height);
            double x=localX(mx), y=localY(my);
            field.begin(g,x,y,selected,menu.getCarried().isEmpty(),true);
            for(var s:menu.slots)if(!hideSlot(s)) {
                boolean over=inside(x,y,s.x-1,s.y-1,18,18);
                int size=s.index>=CoopInventoryMenu.PATIENT_SLOTS+27?22:18;
                FieldArt.tile(g,s.x+8-size/2,s.y+8-size/2,size,over?1:0);
            }
            g.pose().popMatrix();
            return;
        }
        extractTransparentBackground(g);
        CoopPatientScreen.extractPatientMonitor(g,CoopPatientLayout.forScreen(width,height));
        g.pose().pushMatrix();g.pose().translate(originX,originY);g.pose().scale(scale,scale);
        MedicalInventoryAppearance.body(g,font,CoopPatientScreen.snapshot(),CoopPatientScreen.patientSkin(),selected,localX(mx),localY(my));
        g.fill(266,0,450,249,0xFF090909);g.outline(266,0,184,249,0xFF626262);
        for(Slot slot:menu.slots)if(slot.index<27||slot.index>=36)MedicalInventoryAppearance.slot(g,slot.x,slot.y);
        MedicalInventoryAppearance.hotbar(g);
        boolean hover=inside(localX(mx),localY(my),270,223,176,22);
        g.fill(270,223,446,245,hover?0xFF383838:0xFF202020);
        g.outline(270,223,176,22,hover?0xFFE4E4E4:0xFF777777);
        g.centeredText(font,Component.translatable("gui.back").getString(),358,230,0xFFE7E7E7);
        g.pose().popMatrix();
    }
    @Override protected void extractLabels(GuiGraphicsExtractor g) {
        if(field!=null)return;
        int mx=g.mouseX(), my=g.mouseY();
        var lines=font.split(title,168);
        for(int i=0;i<Math.min(3,lines.size());i++)g.text(font,lines.get(i),274,7+i*10,0xFFF0F0F0,false);
        g.text(font,Component.translatable(selected.translationKey()),274,42,0xFFD6D6D6,false);
        g.text(font,Component.translatable("container.inventory"),30,153,0xFFE3E3E3,false);
        g.text(font,Component.translatable("abjection.coop.your_supplies"),278,76,0xFFE3E3E3,false);
    }
    @Override public void extractRenderState(GuiGraphicsExtractor g) {
        int mx=g.mouseX(), my=g.mouseY(); float partial=g.partialTicks();
        g.pose().pushMatrix();g.pose().translate(originX,originY);g.pose().scale(scale,scale);
        extractCanvas(g,(int)localX(mx),(int)localY(my));
        for(Slot slot:menu.slots)if(!hideSlot(slot))MedicalSupplyOverlay.extract(g,slot.getItem(),slot.x,slot.y);
        g.pose().popMatrix();
        if(field!=null) {
            MedicalPanelRenderer.extractTooltip(g,field.view.monitor(),mx,my);
            return;
        }
        CoopPatientScreen.extractPatientTooltip(g,CoopPatientScreen.snapshot(),selected,localX(mx),localY(my),mx,my,width);
        if(minecraft.gui.screen()==this&&minecraft.isWindowActive()) {
            g.nextStratum();g.pose().pushMatrix();g.pose().translate(mx,my);g.pose().scale(.28f,.28f);
            CuMedicalHand.extract(g,0,0,0,0,!menu.getCarried().isEmpty());g.pose().popMatrix();cursor.hide(minecraft.getWindow().handle());
        }else cursor.restore();
    }
    private static boolean inside(double x,double y,int bx,int by,int w,int h){return x>=bx&&x<bx+w&&y>=by&&y<by+h;}
    @Override public boolean mouseClicked(MouseButtonEvent e,boolean doubleClick){
        double x=localX(e.x()),y=localY(e.y());
        if(e.button()==SDLMouse.SDL_BUTTON_LEFT) {
            if(field!=null?PatientField.CLOSE.contains(x,y):inside(x,y,270,223,176,22)){onClose();return true;}
            if(field!=null&&FieldLayout.TURN.contains(x,y)){field.rotate();return true;}
            var part=field!=null?field.pointed(x,y):MinecraftBodyLayout.partAt(x,y,MedicalInventoryAppearance.slim(CoopPatientScreen.patientSkin()),p->CoopPatientScreen.snapshot().part(p).amputated());
            if(part!=null){selected=part;return true;}
        }
        pointer=local(e);
        try{return super.mouseClicked(pointer,doubleClick);}
        finally{pointer=null;}
    }
    @Override public boolean mouseReleased(MouseButtonEvent e){
        pointer=local(e);
        try{return super.mouseReleased(pointer);}
        finally{pointer=null;}
    }
    @Override public boolean mouseDragged(MouseButtonEvent e,double dx,double dy){
        pointer=local(e);
        try{return super.mouseDragged(pointer,dx/scale,dy/scale);}
        finally{pointer=null;}
    }
    @Override public boolean mouseScrolled(double x,double y,double horizontal,double vertical){return super.mouseScrolled(localX(x),localY(y),horizontal,vertical);}
    @Override public void mouseMoved(double x,double y){super.mouseMoved(localX(x),localY(y));}
    @Override public void removed(){cursor.restore();super.removed();}
    @Override public void onClose() {
        super.onClose();
        if(CoopPatientScreen.active())minecraft.gui.setScreen(new CoopPatientScreen());
    }
    @Override public boolean isPauseScreen(){return false;}
}
