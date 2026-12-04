package io.github.safedecimal.decayingaftermath.client;

import io.github.safedecimal.decayingaftermath.medical.CoopInventoryMenu;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;

/** Native container interactions and synchronization; every patient slot is guarded on the server. */
public final class CoopPatientInventoryScreen extends AbstractContainerScreen<CoopInventoryMenu> {
    private float scale=1;
    private int originX,originY;
    public CoopPatientInventoryScreen(CoopInventoryMenu menu,Inventory inventory,Component title){super(menu,inventory,title,176,222);}
    @Override protected void init() {
        super.init();leftPos=topPos=0;
        scale=Math.max(.25f,Math.min(1f,Math.min((width-12f)/imageWidth,(height-12f)/imageHeight)));
        originX=Math.round((width-imageWidth*scale)/2);originY=Math.round((height-imageHeight*scale)/2);
    }
    private double localX(double x){return (x-originX)/scale;}
    private double localY(double y){return (y-originY)/scale;}
    private MouseButtonEvent local(MouseButtonEvent e){return new MouseButtonEvent(localX(e.x()),localY(e.y()),e.buttonInfo());}
    @Override public void extractBackground(GuiGraphicsExtractor g,int mx,int my,float partial) {
        extractTransparentBackground(g);
        g.pose().pushMatrix();g.pose().translate(originX,originY);g.pose().scale(scale,scale);
        g.fill(leftPos,topPos,leftPos+imageWidth,topPos+imageHeight,0xF0212C27);
        g.outline(leftPos,topPos,imageWidth,imageHeight,0xFF86A795);
        for(Slot slot:menu.slots) {
            int x=leftPos+slot.x,y=topPos+slot.y;
            g.fill(x-1,y-1,x+17,y+17,0xFF60776A);g.fill(x,y,x+16,y+16,0xFF26382D);
        }
        g.pose().popMatrix();
    }
    @Override protected void extractLabels(GuiGraphicsExtractor g,int mx,int my) {
        g.text(font,title,8,6,0xFFE2EFE8,false);
        g.text(font,Component.translatable("abjection.coop.equipment"),8,118,0xFFAFC6B8,false);
        g.text(font,playerInventoryTitle,8,127,0xFFD6E8DD,false);
    }
    @Override public void extractRenderState(GuiGraphicsExtractor g,int mx,int my,float partial) {
        g.pose().pushMatrix();g.pose().translate(originX,originY);g.pose().scale(scale,scale);
        super.extractRenderState(g,(int)localX(mx),(int)localY(my),partial);
        g.pose().popMatrix();extractTooltip(g,mx,my);
    }
    @Override public boolean mouseClicked(MouseButtonEvent e,boolean doubleClick){return super.mouseClicked(local(e),doubleClick);}
    @Override public boolean mouseReleased(MouseButtonEvent e){return super.mouseReleased(local(e));}
    @Override public boolean mouseDragged(MouseButtonEvent e,double dx,double dy){return super.mouseDragged(local(e),dx/scale,dy/scale);}
    @Override public boolean mouseScrolled(double x,double y,double horizontal,double vertical){return super.mouseScrolled(localX(x),localY(y),horizontal,vertical);}
    @Override public void mouseMoved(double x,double y){super.mouseMoved(localX(x),localY(y));}
    @Override public void onClose() {
        super.onClose();
        if(CoopPatientScreen.active())minecraft.gui.setScreen(new CoopPatientScreen());
    }
    @Override public boolean isPauseScreen(){return false;}
}
