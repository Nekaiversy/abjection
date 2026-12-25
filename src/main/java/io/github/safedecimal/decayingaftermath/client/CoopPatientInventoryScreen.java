package io.github.safedecimal.decayingaftermath.client;

import com.mojang.blaze3d.platform.InputConstants;
import io.github.safedecimal.decayingaftermath.client.mixin.SlotPositionAccessor;
import io.github.safedecimal.decayingaftermath.medical.BodyPart;
import io.github.safedecimal.decayingaftermath.medical.CoopInventoryMenu;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import org.lwjgl.sdl.SDLMouse;

/** The same anatomical inventory as self, backed by server-guarded patient slots. */
public final class CoopPatientInventoryScreen extends CanvasContainerScreen<CoopInventoryMenu> {
    private final ProcedureCursor cursor=new ProcedureCursor();
    private float scale=1;
    private int originX,originY;
    private BodyPart selected=BodyPart.TORSO;
    public CoopPatientInventoryScreen(CoopInventoryMenu menu,Inventory inventory,Component title){super(menu,inventory,title,CoopPatientLayout.WIDTH,CoopPatientLayout.HEIGHT);}
    @Override protected void init() {
        super.init();leftPos=topPos=0;
        var view=CoopPatientLayout.forScreen(width,height);
        scale=view.scale();originX=view.x();originY=view.y();
        for(int index=0;index<menu.slots.size();index++) {
            var pos=index<CoopInventoryMenu.PATIENT_SLOTS?CoopPatientLayout.patientSlot(index):CoopPatientLayout.helperSlot(index);
            var slot=(SlotPositionAccessor)(Object)menu.slots.get(index);
            slot.decayingAftermath$setX(pos.x());slot.decayingAftermath$setY(pos.y());
        }
        updateSlotWidgets();
    }
    @Override protected double virtualX(double x){return (x-originX)/scale;}
    @Override protected double virtualY(double y){return (y-originY)/scale;}
    private MouseButtonEvent local(MouseButtonEvent e){return new MouseButtonEvent(virtualX(e.x()),virtualY(e.y()),e.buttonInfo());}
    @Override public void extractBackground(GuiGraphicsExtractor g) {
        int mx=g.mouseX(), my=g.mouseY(); float partial=g.partialTicks();
        extractTransparentBackground(g);
        CoopPatientScreen.extractPatientMonitor(g,CoopPatientLayout.forScreen(width,height));
        g.pose().pushMatrix();g.pose().translate(originX,originY);g.pose().scale(scale,scale);
        MedicalInventoryAppearance.body(g,font,CoopPatientScreen.snapshot(),CoopPatientScreen.patientSkin(),selected,virtualX(mx),virtualY(my));
        g.fill(266,0,450,249,0xFF090909);g.outline(266,0,184,249,0xFF626262);
        for(Slot slot:menu.slots)if(slot.index<27||slot.index>=36)MedicalInventoryAppearance.slot(g,slot.x,slot.y);
        MedicalInventoryAppearance.hotbar(g);
        boolean hover=inside(virtualX(mx),virtualY(my),270,223,176,22);
        g.fill(270,223,446,245,hover?0xFF383838:0xFF202020);
        g.outline(270,223,176,22,hover?0xFFE4E4E4:0xFF777777);
        g.centeredText(font,Component.translatable("gui.back").getString(),358,230,0xFFE7E7E7);
        g.pose().popMatrix();
    }
    @Override protected void extractLabels(GuiGraphicsExtractor g) {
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
        extractCanvas(g,(int)virtualX(mx),(int)virtualY(my));
        for(Slot slot:menu.slots)MedicalSupplyOverlay.extract(g,slot.getItem(),slot.x,slot.y);
        g.pose().popMatrix();
        CoopPatientScreen.extractPatientTooltip(g,CoopPatientScreen.snapshot(),selected,virtualX(mx),virtualY(my),mx,my,width);
        if(minecraft.gui.screen()==this&&minecraft.isWindowActive()) {
            g.nextStratum();CoopPatientScreen.extractCursorHand(g,mx,my,width,height,!menu.getCarried().isEmpty());
            cursor.hide(minecraft.getWindow().handle());
        }else cursor.restore();
    }
    private static boolean inside(double x,double y,int bx,int by,int w,int h){return x>=bx&&x<bx+w&&y>=by&&y<by+h;}
    @Override public boolean mouseClicked(MouseButtonEvent e,boolean doubleClick){
        double x=virtualX(e.x()),y=virtualY(e.y());
        if(e.button()==SDLMouse.SDL_BUTTON_LEFT) {
            if(inside(x,y,270,223,176,22)){onClose();return true;}
            var part=MinecraftBodyLayout.partAt(x,y,MedicalInventoryAppearance.slim(CoopPatientScreen.patientSkin()),p->CoopPatientScreen.snapshot().part(p).amputated());
            if(part!=null){selected=part;return true;}
        }
        return super.mouseClicked(local(e),doubleClick);
    }
    @Override public boolean mouseReleased(MouseButtonEvent e){return super.mouseReleased(local(e));}
    @Override public boolean mouseDragged(MouseButtonEvent e,double dx,double dy){return super.mouseDragged(local(e),dx/scale,dy/scale);}
    @Override public boolean mouseScrolled(double x,double y,double horizontal,double vertical){
        boolean shift=InputConstants.isKeyDown(InputConstants.KEY_LSHIFT)||InputConstants.isKeyDown(InputConstants.KEY_RSHIFT);
        return HandAxisRotation.shared().scroll(vertical,shift)||super.mouseScrolled(virtualX(x),virtualY(y),horizontal,vertical);
    }
    @Override public void mouseMoved(double x,double y){super.mouseMoved(virtualX(x),virtualY(y));}
    @Override public void removed(){cursor.restore();super.removed();}
    @Override public void onClose() {
        super.onClose();
        if(CoopPatientScreen.active())minecraft.gui.setScreen(new CoopPatientScreen());
    }
    @Override public boolean isPauseScreen(){return false;}
}
