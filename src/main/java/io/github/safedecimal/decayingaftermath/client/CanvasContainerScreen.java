package io.github.safedecimal.decayingaftermath.client;

import io.github.safedecimal.decayingaftermath.client.mixin.GuiPointerAccessor;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.inventory.SlotWidget;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.inventory.ContainerInput;

/** Native 26.4 inventory widgets with medical-canvas coordinates and screen-space deferred tooltips. */
abstract class CanvasContainerScreen<T extends AbstractContainerMenu> extends AbstractContainerScreen<T> {
    private final List<SlotWidget> canvasSlots=new ArrayList<>();
    private int pointerX,pointerY;
    protected CanvasContainerScreen(T menu,Inventory inventory,Component title,int width,int height){super(menu,inventory,title,width,height);}
    @Override protected void updateSlotWidgets(){
        canvasSlots.clear();
        for(Slot slot:menu.slots)canvasSlots.add(new SlotWidget(slot,minecraft,imageWidth,leftPos,topPos,SlotWidget.defaultTooltip(minecraft)){
            @Override protected void extractWidgetRenderState(GuiGraphicsExtractor g){
                if(!hideSlot(slot))super.extractWidgetRenderState(g);
            }
            @Override protected void extractTooltipForNextRenderPass(GuiGraphicsExtractor g){
                if(!hideSlot(slot)&&isHovered()&&slot.hasItem()&&menu.getCarried().isEmpty())
                    g.setTooltipForNextFrame(font,slot.getItem(),pointerX,pointerY);
            }
        });
        setSlotWidgets(canvasSlots);
    }
    protected abstract double virtualX(double x);
    protected abstract double virtualY(double y);

    // Vanilla 26.4 queries the global pointer even during a click. Our slot widgets
    // and the events passed by both medical screens use local canvas coordinates.
    private MouseButtonEvent slotEvent;
    @Override protected SlotWidget getHoveredSlot() {
        var window = minecraft.getWindow();
        double x = slotEvent == null ? virtualX(minecraft.mouseHandler.getScaledXPos(window)) : slotEvent.x();
        double y = slotEvent == null ? virtualY(minecraft.mouseHandler.getScaledYPos(window)) : slotEvent.y();
        for (var widget : canvasSlots) {
            if (widget.slot().isActive() && !hideSlot(widget.slot()) && widget.isMouseOver(x, y)) return widget;
        }
        return null;
    }

    @Override public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        slotEvent = event;
        try { return super.mouseClicked(event, doubleClick); }
        finally { slotEvent = null; }
    }
    @Override public boolean mouseReleased(MouseButtonEvent event) {
        slotEvent = event;
        try { return super.mouseReleased(event); }
        finally { slotEvent = null; }
    }
    @Override public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        slotEvent = event;
        try { return super.mouseDragged(event, dx, dy); }
        finally { slotEvent = null; }
    }
    protected boolean hideSlot(Slot slot){return false;}
    protected final void extractCanvas(GuiGraphicsExtractor g,int mouseX,int mouseY){
        pointerX=g.mouseX();pointerY=g.mouseY();
        GuiPointerAccessor pointer=(GuiPointerAccessor)(Object)g;
        pointer.abjection$mouseX(mouseX);pointer.abjection$mouseY(mouseY);
        try {
            super.extractContents(g);
            if (this instanceof MedicalInventoryScreen screen && screen.jei) {
                pointer.abjection$mouseX(pointerX);
                pointer.abjection$mouseY(pointerY);
                g.pose().pushMatrix();
                g.pose().identity();
                try { extractCarriedItem(g); }
                finally { g.pose().popMatrix(); }
            } else extractCarriedItem(g);
        } finally {pointer.abjection$mouseX(pointerX);pointer.abjection$mouseY(pointerY);}
    }
    protected final SlotWidget widget(Slot slot){
        if(slot==null)return null;
        return canvasSlots.stream().filter(w->w.slot()==slot).findFirst().orElse(null);
    }
    protected void clickCanvasSlot(Slot slot,int id,int button,ContainerInput input){slotClicked(widget(slot),id,button,input);}
}
